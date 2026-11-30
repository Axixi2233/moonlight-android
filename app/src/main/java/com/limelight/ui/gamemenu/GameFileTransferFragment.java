package com.limelight.ui.gamemenu;

import android.app.Activity;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.provider.DocumentsContract;
import android.support.v7.widget.LinearLayoutManager;
import android.support.v7.widget.RecyclerView;
import android.view.View;
import android.webkit.MimeTypeMap;
import android.widget.TextView;
import android.widget.Toast;

import com.limelight.Game;
import com.limelight.R;
import com.limelight.nvstream.http.HostFileTransferException;
import com.limelight.ui.BaseFragmentDialog.BaseGameMenuDialog;
import com.limelight.ui.StarCoreFeatureGuide;
import com.limelight.utils.FileTransferQueue;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** In-session transfer controls and history for the current game stream. */
public final class GameFileTransferFragment extends BaseGameMenuDialog {
    public static final String TAG = "game_file_transfer";
    private static final String DESTINATION_PREF = "file_transfer_download_tree";
    private static final int TREE_GRANTS = Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;

    private enum ExternalActivity {
        UPLOAD_PICKER, DESTINATION_PICKER, FILE_VIEWER
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable refreshHistory = new Runnable() {
        @Override public void run() {
            if (root == null) return;
            updateHistory();
            main.postDelayed(this, 400);
        }
    };

    private ExecutorService worker;
    private FileTransferQueue queue;
    private FileTransferHistoryViews history;
    private RecyclerView historyList;
    private View root;
    private View back;
    private TextView status;
    private JSONArray shares = new JSONArray();
    private int generation;
    private ExternalActivity externalActivity;
    private View externalFocus;
    private List<JSONObject> pendingDownloads = Collections.emptyList();

    @Override public int getLayoutRes() {
        return R.layout.dialog_game_menu_file_transfer;
    }

    @Override public void bindView(View view) {
        root = view;
        back = view.findViewById(R.id.ibtn_back);
        status = view.findViewById(R.id.transfer_status);
        historyList = view.findViewById(R.id.transfer_history_list);
        back.setOnClickListener(button -> dismiss());

        worker = Executors.newSingleThreadExecutor();
        queue = ((Game) getActivity()).getFileTransferQueue();
        history = new FileTransferHistoryViews(queue, this::pickUploads, button -> openBrowser(),
                button -> loadInfo(), this::openDownloadedFile);
        historyList.setLayoutManager(new LinearLayoutManager(view.getContext()));
        historyList.setItemAnimator(null);
        historyList.setAdapter(history);
        updateSaveLocation();
        updateHistory();
        back.requestFocus();
        if (queue == null) showStatus(R.string.file_transfer_unavailable_session);
        else loadInfo();
    }

    @Override public void onStart() {
        super.onStart();
        main.removeCallbacks(refreshHistory);
        main.post(refreshHistory);
    }

    @Override public void onStop() {
        main.removeCallbacks(refreshHistory);
        super.onStop();
    }

    @Override public void onDismiss(DialogInterface dialog) {
        closeBrowser();
        if (getTargetFragment() instanceof GameMenuFragment) {
            ((GameMenuFragment) getTargetFragment()).focusFileTransferItem();
        }
        super.onDismiss(dialog);
    }

    @Override public void onDestroyView() {
        ++generation;
        main.removeCallbacksAndMessages(null);
        worker.shutdownNow();
        historyList.setAdapter(null);
        root = null;
        super.onDestroyView();
    }

    /** Close both transfer dialogs when the stream goes into the background. */
    public void dismissWithBrowser() {
        closeBrowser();
        dismissAllowingStateLoss();
    }

    private void loadInfo() {
        history.setHostOptions("", false, false, false);
        showStatus(R.string.file_transfer_loading);
        request("info", Collections.emptyMap(), (result, error) -> {
            if (error != null) {
                int message = failureMessage(error, R.string.file_transfer_load_failed);
                showStatus(message);
                if (message == R.string.file_transfer_unsupported) {
                    StarCoreFeatureGuide.show(getActivity(), R.string.file_transfer_title);
                } else if (message == R.string.file_transfer_load_failed) {
                    history.setHostOptions("", false, false, true);
                    history.focusFirstAction(historyList);
                }
                return;
            }

            shares = result.optJSONArray("shares");
            if (shares == null) shares = new JSONArray();
            String path = result.optString("receive_path");
            String location = path.isEmpty() ? "" : getString(R.string.file_transfer_receive_location, path);
            history.setHostOptions(location, !path.isEmpty(), true, false);
            showStatus(0);
            if (back.hasFocus() || root.findFocus() == null) {
                history.focusFirstAction(historyList);
            }
        });
    }

    private void updateHistory() {
        if (queue != null) history.update(queue.snapshot());
    }

    private void openBrowser() {
        if (getFragmentManager().findFragmentByTag(GameFileBrowserFragment.TAG) != null) {
            return;
        }
        GameFileBrowserFragment browser = GameFileBrowserFragment.create(shares);
        browser.setTargetFragment(this, 0);
        browser.setWidth(getViewSize());
        browser.show(getFragmentManager(), GameFileBrowserFragment.TAG);
    }

    private void closeBrowser() {
        if (getFragmentManager() == null) return;
        android.app.Fragment browser = getFragmentManager().findFragmentByTag(GameFileBrowserFragment.TAG);
        if (browser instanceof GameFileBrowserFragment) {
            ((GameFileBrowserFragment) browser).dismissAllowingStateLoss();
        }
    }

    void onBrowserDismissed() {
        if (root != null && getDialog() != null && getDialog().isShowing()) {
            history.focusBrowse(historyList);
        }
    }

    private void pickUploads(View source) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if (!launch(intent, ExternalActivity.UPLOAD_PICKER, source)) {
            toast(R.string.file_transfer_picker_unavailable);
        }
    }

    void downloadFiles(List<JSONObject> downloads, View source) {
        if (queue == null || downloads.isEmpty() || externalActivity != null) return;
        Uri destination = getDestinationTree();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q || destination != null) {
            enqueueDownloads(downloads, destination);
            return;
        }

        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(TREE_GRANTS | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents", "primary:Download"));
        }
        pendingDownloads = downloads;
        if (!launch(intent, ExternalActivity.DESTINATION_PICKER, source)) {
            pendingDownloads = Collections.emptyList();
            toast(R.string.file_transfer_picker_unavailable);
        }
    }

    private void enqueueDownloads(List<JSONObject> downloads, Uri destination) {
        queue.enqueueDownloads(downloads, destination);
        updateSaveLocation();
        updateHistory();
        closeBrowser();
    }

    private Uri getDestinationTree() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return null;
        String saved = preferences().getString(DESTINATION_PREF, null);
        if (saved == null) return null;
        Uri uri = Uri.parse(saved);
        for (UriPermission grant : getActivity().getContentResolver().getPersistedUriPermissions()) {
            if (uri.equals(grant.getUri()) && grant.isReadPermission() && grant.isWritePermission()) return uri;
        }
        return null;
    }

    private void updateSaveLocation() {
        String location = getString(R.string.file_transfer_default_location);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Uri tree = getDestinationTree();
            if (tree == null) {
                location = getString(R.string.file_transfer_choose_location);
            } else if ("com.android.externalstorage.documents".equals(tree.getAuthority())) {
                location = DocumentsContract.getTreeDocumentId(tree);
                if (location.startsWith("primary:")) location = location.substring("primary:".length());
                if (location.isEmpty()) location = getString(R.string.file_transfer_selected_location);
            } else {
                location = getString(R.string.file_transfer_selected_location);
            }
        }
        history.setPhoneLocation(getString(R.string.file_transfer_save_location, location));
    }

    private SharedPreferences preferences() {
        return PreferenceManager.getDefaultSharedPreferences(getActivity());
    }

    private void openDownloadedFile(FileTransferQueue.Job job, View source) {
        Uri uri = job.receivedUri;
        if (!isContentUri(uri)) {
            toast(R.string.file_transfer_open_unavailable);
            return;
        }
        int dot = job.name.lastIndexOf('.');
        String extension = dot < 0 ? "" : job.name.substring(dot + 1).toLowerCase(Locale.ROOT);
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, mime == null ? "*/*" : mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri(job.name, uri));
        if (!launch(intent, ExternalActivity.FILE_VIEWER, source)) {
            toast(R.string.file_transfer_open_unavailable);
        }
    }

    private boolean launch(Intent intent, ExternalActivity action, View source) {
        if (externalActivity != null || getActivity() == null) return false;
        externalActivity = action;
        externalFocus = source;
        if (((Game) getActivity()).startFileTransferActivity(intent)) return true;
        externalActivity = null;
        externalFocus = null;
        return false;
    }

    /** Consume the Game activity's picker result and put focus back on its originating control. */
    public void onExternalActivityResult(int resultCode, Intent result) {
        ExternalActivity action = externalActivity;
        View focus = externalFocus;
        externalActivity = null;
        externalFocus = null;
        if (action == ExternalActivity.UPLOAD_PICKER && resultCode == Activity.RESULT_OK && result != null) {
            LinkedHashSet<Uri> files = new LinkedHashSet<>();
            ClipData items = result.getClipData();
            if (items != null) {
                for (int i = 0; i < items.getItemCount(); ++i) {
                    Uri uri = items.getItemAt(i).getUri();
                    if (isContentUri(uri)) files.add(uri);
                }
            }
            if (isContentUri(result.getData())) files.add(result.getData());
            if (!files.isEmpty()) {
                queue.enqueueUploads(new ArrayList<>(files));
                if (root != null) updateHistory();
            }
        } else if (action == ExternalActivity.DESTINATION_PICKER) {
            List<JSONObject> downloads = pendingDownloads;
            pendingDownloads = Collections.emptyList();
            if (resultCode == Activity.RESULT_OK && result != null) {
                Uri tree = result.getData();
                if (root != null && persistDestination(result, tree)) {
                    enqueueDownloads(downloads, tree);
                }
            }
        }
        if (focus != null) {
            main.post(() -> {
                if (root != null && focus.isShown() && focus.isFocusable()) focus.requestFocus();
            });
        }
    }

    private boolean persistDestination(Intent result, Uri tree) {
        if (isContentUri(tree) && (result.getFlags() & TREE_GRANTS) == TREE_GRANTS) {
            try {
                getActivity().getContentResolver().takePersistableUriPermission(tree, TREE_GRANTS);
                preferences().edit().putString(DESTINATION_PREF, tree.toString()).apply();
                return true;
            } catch (SecurityException | IllegalArgumentException error) {
                // The provider may have revoked access between selection and result delivery.
            }
        }
        toast(R.string.file_transfer_destination_unavailable);
        return false;
    }

    private static boolean isContentUri(Uri uri) {
        return uri != null && "content".equals(uri.getScheme());
    }

    private void showStatus(int message) {
        status.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0) status.setText(message);
    }

    private void toast(int message) {
        Toast.makeText(getActivity(), message, Toast.LENGTH_SHORT).show();
    }

    static int failureMessage(Exception failure, int otherwise) {
        if (failure instanceof HostFileTransferException) {
            switch (((HostFileTransferException) failure).getReason()) {
                case "unsupported":
                    return R.string.file_transfer_unsupported;
                case "disabled":
                    return R.string.file_transfer_disabled;
                case "no_stream":
                    return R.string.file_transfer_unavailable_session;
            }
        }
        return otherwise;
    }

    /** Perform control requests off the UI thread and discard replies for dismissed views. */
    void request(String action, Map<String, String> arguments, Reply reply) {
        Game game = (Game) getActivity();
        int requestGeneration = generation;
        worker.execute(() -> {
            JSONObject result = null;
            Exception failure = null;
            try {
                byte[] body = game.requestFileTransfer(action, arguments, null);
                result = new JSONObject(new String(body, StandardCharsets.UTF_8));
            } catch (IOException | JSONException error) {
                failure = error;
            }
            JSONObject response = result;
            Exception error = failure;
            main.post(() -> {
                if (root != null && generation == requestGeneration) reply.complete(response, error);
            });
        });
    }

    interface Reply {
        void complete(JSONObject result, Exception error);
    }
}
