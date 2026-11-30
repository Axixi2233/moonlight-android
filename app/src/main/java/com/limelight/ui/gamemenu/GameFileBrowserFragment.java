package com.limelight.ui.gamemenu;

import android.content.DialogInterface;
import android.os.Bundle;
import android.support.v7.widget.LinearLayoutManager;
import android.support.v7.widget.RecyclerView;
import android.text.format.Formatter;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.ui.BaseFragmentDialog.BaseGameMenuDialog;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Browses the paired host in its own game-menu dialog and returns selected files to the queue. */
public final class GameFileBrowserFragment extends BaseGameMenuDialog {
    static final String TAG = "game_file_browser";
    private static final String SHARES = "shares";

    private final ArrayDeque<Folder> folders = new ArrayDeque<>();
    private final Map<String, JSONObject> selected = new LinkedHashMap<>();
    private final Bookmark rootBookmark = new Bookmark();

    private JSONArray shares = new JSONArray();
    private RecyclerView list;
    private LinearLayoutManager layout;
    private BrowserAdapter adapter;
    private View back;
    private TextView status;
    private TextView directory;
    private Button download;
    private ViewTreeObserver.OnGlobalLayoutListener pendingFocus;

    static GameFileBrowserFragment create(JSONArray shares) {
        GameFileBrowserFragment browser = new GameFileBrowserFragment();
        Bundle args = new Bundle();
        args.putString(SHARES, shares.toString());
        browser.setArguments(args);
        return browser;
    }

    @Override public int getLayoutRes() {
        return R.layout.dialog_game_menu_file_browser;
    }

    @Override public void bindView(View view) {
        back = view.findViewById(R.id.ibtn_back);
        status = view.findViewById(R.id.transfer_status);
        directory = view.findViewById(R.id.transfer_browser_directory);
        download = view.findViewById(R.id.transfer_download);
        list = view.findViewById(R.id.transfer_browser_list);
        layout = new LinearLayoutManager(view.getContext());
        adapter = new BrowserAdapter();
        list.setLayoutManager(layout);
        list.setItemAnimator(null);
        list.setAdapter(adapter);

        Bundle args = getArguments();
        if (args != null) {
            try {
                shares = new JSONArray(args.getString(SHARES, "[]"));
            } catch (JSONException error) {
                shares = new JSONArray();
            }
        }

        back.setOnClickListener(v -> goBack());
        getDialog().setOnKeyListener((dialog, key, event) -> {
            if (key != KeyEvent.KEYCODE_BACK) return false;
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) goBack();
            return true;
        });
        download.setOnClickListener(v -> {
            GameFileTransferFragment transfer = transferPanel();
            if (transfer != null && !selected.isEmpty()) {
                transfer.downloadFiles(new ArrayList<>(selected.values()), v);
            }
        });
        updateDownloadButton();
        render(bookmark(), true);
    }

    @Override public void onDismiss(DialogInterface dialog) {
        GameFileTransferFragment transfer = transferPanel();
        if (transfer != null) transfer.onBrowserDismissed();
        super.onDismiss(dialog);
    }

    @Override public void onDestroyView() {
        clearPendingFocus();
        list.setAdapter(null);
        list = null;
        super.onDestroyView();
    }

    private GameFileTransferFragment transferPanel() {
        return getTargetFragment() instanceof GameFileTransferFragment
                ? (GameFileTransferFragment) getTargetFragment() : null;
    }

    private void goBack() {
        if (folders.isEmpty()) {
            dismiss();
            return;
        }
        folders.pop();
        render(bookmark(), true);
    }

    private void enterFolder(long share, String path, String label) {
        boolean restoreFocus = rememberLocation(bookmark());
        Folder folder = new Folder(share, path, label);
        folders.push(folder);
        loadPage(folder, restoreFocus);
    }

    private void loadPage(Folder folder, boolean moveFocus) {
        GameFileTransferFragment transfer = transferPanel();
        if (transfer == null || folder.loading || folder.nextOffset < 0) return;
        folder.loading = true;
        folder.error = 0;
        long offset = folder.nextOffset;
        render(folder.bookmark, moveFocus);
        Map<String, String> arguments = new HashMap<>();
        arguments.put("share", Long.toString(folder.share));
        arguments.put("path", folder.path);
        arguments.put("offset", Long.toString(offset));
        transfer.request("list", arguments, (result, error) -> {
            if (list == null) return;
            folder.loading = false;
            JSONArray entries = result == null ? null : result.optJSONArray("entries");
            boolean firstPage = offset == 0;
            String firstAddedPath = null;
            if (error != null || entries == null) {
                folder.error = GameFileTransferFragment.failureMessage(error, R.string.file_transfer_folder_failed);
            } else {
                for (int i = 0; i < entries.length(); i++) {
                    JSONObject entry = entries.optJSONObject(i);
                    if (entry == null || !entry.has("name") || !entry.has("path")) continue;
                    String path = entry.optString("path");
                    if (!folder.entries.containsKey(path)) {
                        if (firstAddedPath == null) firstAddedPath = path;
                        folder.entries.put(path, entry);
                    }
                }
                long next = result.optLong("next", -1);
                folder.nextOffset = next > offset ? next : -1;
            }
            if (folders.peek() != folder) return;

            boolean focusInList = rememberLocation(folder.bookmark);
            if (focusInList && "more".equals(folder.bookmark.focusKey) && firstAddedPath != null) {
                folder.bookmark.focusKey = fileKey(folder.share, firstAddedPath);
            }
            render(folder.bookmark, focusInList || (moveFocus && back.hasFocus() && firstPage));
        });
    }

    private void render(Bookmark bookmark, boolean moveFocus) {
        Folder folder = folders.peek();
        List<BrowserRow> rows = new ArrayList<>();
        int message = 0;
        if (folder == null) {
            for (int i = 0; i < shares.length(); i++) {
                JSONObject share = shares.optJSONObject(i);
                if (share == null || !share.has("id")) continue;
                long id = share.optLong("id");
                String name = share.optString("name");
                rows.add(new BrowserRow("share-" + id, name, "", true, false, true,
                        () -> enterFolder(id, "", name)));
            }
            if (rows.isEmpty()) message = R.string.file_transfer_no_shares;
        } else {
            for (JSONObject entry : folder.entries.values()) {
                BrowserRow row = buildEntryRow(folder, entry);
                if (row != null) rows.add(row);
            }
            if (folder.nextOffset > 0 || folder.error != 0) {
                int text = folder.error == 0 ? R.string.file_transfer_more : R.string.file_transfer_retry;
                rows.add(new BrowserRow("more", getString(text), "", false, false, true, () -> {
                    boolean focused = rememberLocation(folder.bookmark);
                    loadPage(folder, focused);
                }));
            }
            if (folder.loading) message = R.string.file_transfer_loading_folder;
            else if (folder.error != 0) message = folder.error;
            else if (rows.isEmpty()) message = R.string.file_transfer_empty_folder;
        }
        directory.setVisibility(folder == null ? View.GONE : View.VISIBLE);
        if (folder != null) directory.setText(folder.label);
        status.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0) status.setText(message);
        adapter.replaceRows(rows);
        restoreLocation(bookmark, moveFocus);
    }

    private BrowserRow buildEntryRow(Folder folder, JSONObject entry) {
        String name = entry.optString("name");
        String path = entry.optString("path");
        String key = fileKey(folder.share, path);
        if (entry.optBoolean("directory")) {
            return new BrowserRow(key, name, getString(R.string.file_transfer_folder), true, false, true,
                    () -> enterFolder(folder.share, path, folder.label + " / " + name));
        }
        try {
            entry.put("share", folder.share);
        } catch (JSONException error) {
            return null;
        }
        String size = Formatter.formatShortFileSize(getActivity(), entry.optLong("size"));
        return new BrowserRow(key, name, size, false, true, true, () -> {
            if (selected.containsKey(key)) selected.remove(key);
            else selected.put(key, entry);
            int position = adapter.indexOf(key);
            if (position != RecyclerView.NO_POSITION) adapter.notifyItemChanged(position);
            updateDownloadButton();
        });
    }

    private static String fileKey(long share, String path) {
        return "file-" + share + ":" + path;
    }

    private Bookmark bookmark() {
        Folder folder = folders.peek();
        return folder == null ? rootBookmark : folder.bookmark;
    }

    private boolean rememberLocation(Bookmark bookmark) {
        int first = layout.findFirstVisibleItemPosition();
        View firstView = layout.findViewByPosition(first);
        if (firstView != null) {
            bookmark.position = first;
            bookmark.offset = layout.getDecoratedTop(firstView) - list.getPaddingTop();
        }
        View focused = list.getFocusedChild();
        if (focused == null || !(focused.getTag() instanceof String)) return false;
        bookmark.focusKey = (String) focused.getTag();
        return true;
    }

    private void restoreLocation(Bookmark bookmark, boolean moveFocus) {
        clearPendingFocus();
        int count = adapter.getItemCount();
        if (count == 0) {
            if (moveFocus) back.requestFocus();
            return;
        }
        int first = Math.min(bookmark.position, count - 1);
        int focused = adapter.indexOf(bookmark.focusKey);
        if (focused == RecyclerView.NO_POSITION) focused = first;
        layout.scrollToPositionWithOffset(first, bookmark.offset);
        if (!moveFocus) return;

        int target = focused;
        pendingFocus = () -> {
            clearPendingFocus();
            View item = layout.findViewByPosition(target);
            if (item == null || !item.isFocusable() || !item.requestFocus()) {
                back.requestFocus();
            }
        };
        list.getViewTreeObserver().addOnGlobalLayoutListener(pendingFocus);
    }

    private void clearPendingFocus() {
        if (pendingFocus != null) {
            ViewTreeObserver observer = list.getViewTreeObserver();
            if (observer.isAlive()) observer.removeOnGlobalLayoutListener(pendingFocus);
            pendingFocus = null;
        }
    }

    private void updateDownloadButton() {
        int count = selected.size();
        download.setEnabled(count > 0);
        download.setFocusable(count > 0);
        download.setAlpha(count > 0 ? 1f : 0.55f);
        download.setBackgroundResource(count > 0 ? R.drawable.ic_game_menu_btn_green_selector
                : R.drawable.ic_game_menu_btn_selector);
        if (count > 0) download.setText(getString(R.string.file_transfer_download_count, count));
        else download.setText(R.string.file_transfer_download);
    }

    private final class BrowserAdapter extends RecyclerView.Adapter<BrowserHolder> {
        private final Map<String, Long> itemIds = new HashMap<>();
        private List<BrowserRow> rows = new ArrayList<>();

        BrowserAdapter() {
            setHasStableIds(true);
        }

        void replaceRows(List<BrowserRow> rows) {
            this.rows = rows;
            notifyDataSetChanged();
        }

        int indexOf(String key) {
            for (int index = 0; index < rows.size(); index++) {
                if (rows.get(index).key.equals(key)) return index;
            }
            return RecyclerView.NO_POSITION;
        }

        @Override public long getItemId(int position) {
            String key = rows.get(position).key;
            Long id = itemIds.get(key);
            if (id == null) {
                id = (long) itemIds.size();
                itemIds.put(key, id);
            }
            return id;
        }

        @Override public int getItemCount() {
            return rows.size();
        }

        @Override public BrowserHolder onCreateViewHolder(ViewGroup parent, int type) {
            return new BrowserHolder(LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_game_menu_file_browser, parent, false));
        }

        @Override public void onBindViewHolder(BrowserHolder holder, int position) {
            BrowserRow row = rows.get(position);
            boolean checked = row.selectable && selected.containsKey(row.key);
            holder.itemView.setTag(row.key);
            holder.itemView.setEnabled(row.enabled);
            holder.itemView.setFocusable(row.enabled);
            holder.itemView.setAlpha(row.enabled ? 1f : 0.45f);
            holder.itemView.setSelected(checked);
            holder.itemView.setOnClickListener(view -> row.action.run());
            holder.itemView.setClickable(row.enabled);
            holder.name.setText(row.title);
            holder.detail.setText(row.detail);
            holder.detail.setVisibility(row.detail.isEmpty() ? View.GONE : View.VISIBLE);
            holder.arrow.setVisibility(row.arrow ? View.VISIBLE : View.GONE);
            holder.check.setVisibility(checked ? View.VISIBLE : View.GONE);
            String description = row.title + (row.detail.isEmpty() ? "" : "，" + row.detail);
            if (checked) description += "，" + getString(R.string.file_transfer_selected);
            holder.itemView.setContentDescription(description);
        }
    }

    private static final class BrowserHolder extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView detail;
        final ImageView arrow;
        final TextView check;

        BrowserHolder(View item) {
            super(item);
            name = item.findViewById(R.id.transfer_browser_name);
            detail = item.findViewById(R.id.transfer_browser_detail);
            arrow = item.findViewById(R.id.transfer_browser_arrow);
            check = item.findViewById(R.id.transfer_browser_check);
        }
    }

    private static final class BrowserRow {
        final String key;
        final String title;
        final String detail;
        final boolean arrow;
        final boolean selectable;
        final boolean enabled;
        final Runnable action;

        BrowserRow(String key, String title, String detail, boolean arrow, boolean selectable,
                   boolean enabled, Runnable action) {
            this.key = key;
            this.title = title;
            this.detail = detail;
            this.arrow = arrow;
            this.selectable = selectable;
            this.enabled = enabled;
            this.action = action;
        }
    }

    private static final class Bookmark {
        int position;
        int offset;
        String focusKey;
    }

    private static final class Folder {
        final long share;
        final String path;
        final String label;
        final Bookmark bookmark = new Bookmark();
        final Map<String, JSONObject> entries = new LinkedHashMap<>();
        long nextOffset;
        boolean loading;
        int error;

        Folder(long share, String path, String label) {
            this.share = share;
            this.path = path;
            this.label = label;
        }
    }
}
