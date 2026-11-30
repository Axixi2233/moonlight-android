package com.limelight.ui.gamemenu;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.support.annotation.NonNull;
import android.support.v7.util.DiffUtil;
import android.support.v7.widget.RecyclerView;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.utils.FileTransferQueue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Recycles the main panel's controls and history in one scrollable list. */
final class FileTransferHistoryViews extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    interface OpenFile {
        void open(FileTransferQueue.Job job, View source);
    }

    private static final long SEND = 1;
    private static final long RECEIVE_LOCATION = 2;
    private static final long BROWSE = 3;
    private static final long PHONE_LOCATION = 4;
    private static final long RETRY = 5;
    private static final long INCOMING_HEADER = 6;
    private static final long OUTGOING_HEADER = 7;
    private static final long INCOMING_EMPTY = 8;
    private static final long OUTGOING_EMPTY = 9;

    private static final int ACTION = 0;
    private static final int NOTE = 1;
    private static final int HEADER = 2;
    private static final int JOB = 3;
    private static final Object CONTENT_CHANGED = new Object();

    private final FileTransferQueue queue;
    private final View.OnClickListener send;
    private final View.OnClickListener browse;
    private final View.OnClickListener retry;
    private final OpenFile openFile;
    private Map<FileTransferQueue.Job, JobItem> jobSnapshots = new IdentityHashMap<>();
    private List<JobItem> incoming = Collections.emptyList();
    private List<JobItem> outgoing = Collections.emptyList();
    private List<Item> items = Collections.emptyList();
    private long nextJobId = OUTGOING_EMPTY + 1;
    private boolean incomingExpanded = true;
    private boolean outgoingExpanded = true;
    private String receiveLocation = "";
    private String phoneLocation = "";
    private boolean sendEnabled;
    private boolean browseEnabled;
    private boolean retryVisible;
    private int focusGeneration;

    FileTransferHistoryViews(FileTransferQueue queue, View.OnClickListener send,
                             View.OnClickListener browse, View.OnClickListener retry, OpenFile openFile) {
        this.queue = queue;
        this.send = send;
        this.browse = browse;
        this.retry = retry;
        this.openFile = openFile;
        setHasStableIds(true);
        update(queue == null ? Collections.emptyList() : queue.snapshot());
    }

    /** Snapshot each job's changing state so the diff measures changes since the last update. */
    void update(List<FileTransferQueue.Job> jobs) {
        Map<FileTransferQueue.Job, JobItem> updated = new IdentityHashMap<>(jobs.size());
        List<JobItem> downloads = new ArrayList<>();
        List<JobItem> uploads = new ArrayList<>();
        for (FileTransferQueue.Job job : jobs) {
            JobItem previous = jobSnapshots.get(job);
            JobItem snapshot;
            if (previous == null) {
                snapshot = new JobItem(nextJobId++, job);
            } else if (previous.state == FileTransferQueue.State.COMPLETED) {
                snapshot = previous;
            } else {
                snapshot = new JobItem(previous.id, job);
            }
            updated.put(job, snapshot);
            (job.incoming ? downloads : uploads).add(snapshot);
        }
        jobSnapshots = updated;
        incoming = downloads;
        outgoing = uploads;
        submitItems();
    }

    /** Update paired-host actions and the host's actual receive path. */
    void setHostOptions(String receiveLocation, boolean sendEnabled, boolean browseEnabled, boolean retryVisible) {
        this.receiveLocation = receiveLocation;
        this.sendEnabled = sendEnabled && queue != null;
        this.browseEnabled = browseEnabled && queue != null;
        this.retryVisible = retryVisible;
        submitItems();
    }

    /** Update the localized label for the phone's download destination. */
    void setPhoneLocation(String location) {
        phoneLocation = location;
        submitItems();
    }

    void focusFirstAction(RecyclerView list) {
        if (sendEnabled) focusAction(list, SEND);
        else if (browseEnabled) focusAction(list, BROWSE);
        else if (retryVisible) focusAction(list, RETRY);
    }

    void focusBrowse(RecyclerView list) {
        if (browseEnabled) focusAction(list, BROWSE);
    }

    private void focusAction(RecyclerView list, long itemId) {
        int request = ++focusGeneration;
        list.post(new Runnable() {
            private int remainingAttempts = 6;
            private boolean scrolled;

            @Override public void run() {
                if (request != focusGeneration || list.getAdapter() != FileTransferHistoryViews.this) return;
                RecyclerView.ViewHolder holder = list.findViewHolderForItemId(itemId);
                if (holder != null && holder.getAdapterPosition() != RecyclerView.NO_POSITION
                        && holder.itemView.isFocusable()) {
                    holder.itemView.requestFocus();
                    return;
                }
                int position = positionOf(itemId);
                if (position == RecyclerView.NO_POSITION) return;
                if (!scrolled && !list.isComputingLayout()) {
                    list.scrollToPosition(position);
                    scrolled = true;
                }
                if (--remainingAttempts > 0) list.postOnAnimation(this);
            }
        });
    }

    private int positionOf(long id) {
        for (int index = 0; index < items.size(); ++index) {
            if (items.get(index).id == id) return index;
        }
        return RecyclerView.NO_POSITION;
    }

    private void submitItems() {
        List<Item> previous = items;
        List<Item> updated = new ArrayList<>(incoming.size() + outgoing.size() + 9);
        updated.add(new ActionItem(SEND, R.string.file_transfer_send, sendEnabled));
        if (!TextUtils.isEmpty(receiveLocation)) updated.add(new NoteItem(RECEIVE_LOCATION, receiveLocation, 0));
        updated.add(new ActionItem(BROWSE, R.string.file_transfer_browse, browseEnabled));
        if (!TextUtils.isEmpty(phoneLocation)) updated.add(new NoteItem(PHONE_LOCATION, phoneLocation, 0));
        if (retryVisible) updated.add(new ActionItem(RETRY, R.string.file_transfer_retry, true));
        appendSection(updated, incoming, true, incomingExpanded);
        appendSection(updated, outgoing, false, outgoingExpanded);
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override public int getOldListSize() { return previous.size(); }
            @Override public int getNewListSize() { return updated.size(); }

            @Override public boolean areItemsTheSame(int oldPosition, int newPosition) {
                return previous.get(oldPosition).id == updated.get(newPosition).id;
            }

            @Override public boolean areContentsTheSame(int oldPosition, int newPosition) {
                Item old = previous.get(oldPosition);
                Item next = updated.get(newPosition);
                return old == next || old.sameContents(next);
            }

            @Override public Object getChangePayload(int oldPosition, int newPosition) {
                return CONTENT_CHANGED;
            }
        }, false);
        items = updated;
        diff.dispatchUpdatesTo(this);
    }

    private void appendSection(List<Item> items, List<JobItem> jobs, boolean incoming, boolean expanded) {
        boolean canClear = false;
        for (JobItem job : jobs) {
            if (job.state != FileTransferQueue.State.QUEUED
                    && job.state != FileTransferQueue.State.TRANSFERRING) {
                canClear = queue != null;
                break;
            }
        }
        items.add(new HeaderItem(incoming, jobs.size(), expanded, canClear));
        if (!expanded) return;
        if (jobs.isEmpty()) {
            items.add(new NoteItem(incoming ? INCOMING_EMPTY : OUTGOING_EMPTY, null,
                    R.string.file_transfer_empty_history));
        } else {
            items.addAll(jobs);
        }
    }

    @Override public int getItemCount() { return items.size(); }
    @Override public long getItemId(int position) { return items.get(position).id; }
    @Override public int getItemViewType(int position) { return items.get(position).type; }

    @NonNull
    @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        switch (type) {
            case ACTION: return new ActionHolder(horizontal(parent, 48, 8));
            case NOTE: return new NoteHolder(note(parent));
            case HEADER: return new HeaderHolder(horizontal(parent, 26, 12));
            default: return new JobHolder(horizontal(parent, 48, 8));
        }
    }

    @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Item item = items.get(position);
        switch (item.type) {
            case ACTION: {
                ActionItem action = (ActionItem) item;
                View.OnClickListener listener = action.id == SEND ? send : action.id == BROWSE ? browse : retry;
                ((ActionHolder) holder).bind(action, listener);
                break;
            }
            case NOTE:
                ((NoteHolder) holder).bind((NoteItem) item);
                break;
            case HEADER:
                ((HeaderHolder) holder).bind((HeaderItem) item);
                break;
            case JOB:
                ((JobHolder) holder).bind((JobItem) item);
                break;
        }
    }

    private static LinearLayout horizontal(View parent, int height, int marginTop) {
        LinearLayout row = new LinearLayout(parent.getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, HostDisplayMenuViews.dp(parent, height));
        params.topMargin = HostDisplayMenuViews.dp(parent, marginTop);
        row.setLayoutParams(params);
        return row;
    }

    private static void styleAction(LinearLayout row) {
        row.setPaddingRelative(HostDisplayMenuViews.dp(row, 10), 0, HostDisplayMenuViews.dp(row, 10), 0);
        row.setBackgroundResource(R.drawable.ic_game_menu_btn_selector);
        row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
    }

    private static TextView note(View parent) {
        TextView note = new TextView(parent.getContext());
        note.setTextColor(0xffbbbbbb);
        note.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 8);
        RecyclerView.LayoutParams params = new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = HostDisplayMenuViews.dp(parent, 8);
        params.bottomMargin = HostDisplayMenuViews.dp(parent, 5);
        note.setLayoutParams(params);
        return note;
    }

    private static ImageView chevron(LinearLayout row, int size, int marginStart) {
        ImageView chevron = new ImageView(row.getContext());
        chevron.setImageResource(R.drawable.ic_axi_arrow);
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        int pixels = HostDisplayMenuViews.dp(row, size);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(pixels, pixels);
        params.setMarginStart(HostDisplayMenuViews.dp(row, marginStart));
        row.addView(chevron, params);
        return chevron;
    }

    private static final class ActionHolder extends RecyclerView.ViewHolder {
        private final TextView label;
        private final ImageView chevron;

        ActionHolder(LinearLayout row) {
            super(row);
            styleAction(row);
            label = HostDisplayMenuViews.label(row, "", 11, 0xffffffff);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            chevron = chevron(row, 24, 4);
        }

        void bind(ActionItem item, View.OnClickListener listener) {
            label.setText(item.title);
            itemView.setContentDescription(label.getText());
            itemView.setOnClickListener(item.enabled ? listener : null);
            itemView.setClickable(item.enabled);
            itemView.setEnabled(item.enabled);
            itemView.setFocusable(item.enabled);
            itemView.setAlpha(item.enabled ? 1f : 0.45f);
            chevron.setVisibility(item.id == RETRY ? View.GONE : View.VISIBLE);
        }
    }

    private static final class NoteHolder extends RecyclerView.ViewHolder {
        private final TextView label;

        NoteHolder(TextView label) {
            super(label);
            this.label = label;
        }

        void bind(NoteItem item) {
            if (item.title == 0) label.setText(item.text);
            else label.setText(item.title);
        }
    }

    private final class HeaderHolder extends RecyclerView.ViewHolder {
        private final LinearLayout toggle;
        private final TextView label;
        private final ImageView chevron;
        private final TextView clear;

        HeaderHolder(LinearLayout header) {
            super(header);
            toggle = new LinearLayout(header.getContext());
            toggle.setGravity(Gravity.CENTER_VERTICAL);
            toggle.setBackgroundResource(R.drawable.ic_game_menu_history_toggle_selector);
            toggle.setFocusable(true);
            toggle.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            LinearLayout.LayoutParams toggleParams = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1);
            toggleParams.setMarginEnd(HostDisplayMenuViews.dp(header, 8));
            header.addView(toggle, toggleParams);
            label = HostDisplayMenuViews.label(header, "", 12, 0xffffffff);
            label.setTypeface(null, Typeface.BOLD);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            toggle.addView(label, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            chevron = chevron(toggle, 20, 2);

            clear = HostDisplayMenuViews.label(header, header.getResources().getString(
                    R.string.file_transfer_clear_history), 10, 0xffffffff);
            clear.setGravity(Gravity.CENTER);
            int clearPadding = HostDisplayMenuViews.dp(header, 8);
            clear.setPaddingRelative(clearPadding, 0, clearPadding, 0);
            clear.setBackgroundResource(R.drawable.ic_game_menu_btn_selector);
            header.addView(clear, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        void bind(HeaderItem item) {
            int title = item.incoming ? R.string.file_transfer_incoming : R.string.file_transfer_outgoing;
            String text = label.getResources().getString(title, item.count);
            label.setText(text);
            int state = item.expanded ? R.string.file_transfer_history_expanded : R.string.file_transfer_history_collapsed;
            toggle.setContentDescription(label.getResources().getString(state, text));
            chevron.setRotation(item.expanded ? -90f : 90f);
            toggle.setOnClickListener(view -> {
                view.requestFocus();
                if (item.incoming) incomingExpanded = !incomingExpanded;
                else outgoingExpanded = !outgoingExpanded;
                submitItems();
            });
            if (!item.canClear && clear.hasFocus()) toggle.requestFocus();
            clear.setOnClickListener(item.canClear ? view -> {
                queue.clearHistory(item.incoming);
                update(queue.snapshot());
            } : null);
            clear.setClickable(item.canClear);
            clear.setEnabled(item.canClear);
            clear.setFocusable(item.canClear);
            clear.setAlpha(item.canClear ? 1f : 0.45f);
        }
    }

    private final class JobHolder extends RecyclerView.ViewHolder {
        private final TextView name;
        private final TextView detail;
        private final TextView action;
        private final ProgressBar progress;

        JobHolder(LinearLayout row) {
            super(row);
            styleAction(row);
            row.setFocusable(true);

            LinearLayout labels = new LinearLayout(row.getContext());
            labels.setOrientation(LinearLayout.VERTICAL);
            row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            name = HostDisplayMenuViews.label(row, "", 11, 0xffffffff);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            labels.addView(name);
            detail = HostDisplayMenuViews.label(row, "", 9, 0xffbbbbbb);
            detail.setSingleLine(true);
            detail.setEllipsize(TextUtils.TruncateAt.END);
            labels.addView(detail);
            progress = new ProgressBar(row.getContext(), null, android.R.attr.progressBarStyleHorizontal);
            progress.setProgressTintList(ColorStateList.valueOf(0xff76c900));
            labels.addView(progress, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, HostDisplayMenuViews.dp(row, 3)));

            action = HostDisplayMenuViews.label(row, "", 11, 0xffdddddd);
            action.setPaddingRelative(HostDisplayMenuViews.dp(row, 10), 0, 0, 0);
            row.addView(action);
        }

        void bind(JobItem item) {
            int percent = item.size > 0 ? (int) Math.min(100, item.transferred * 100.0 / item.size) : 0;
            int actionId = 0;
            String status;
            switch (item.state) {
                case QUEUED:
                    status = string(R.string.file_transfer_waiting);
                    actionId = R.string.file_transfer_cancel;
                    break;
                case TRANSFERRING:
                    String size = Formatter.formatShortFileSize(itemView.getContext(), item.transferred);
                    status = item.size < 0
                            ? string(R.string.file_transfer_progress_unknown, size)
                            : string(R.string.file_transfer_progress, size,
                                    Formatter.formatShortFileSize(itemView.getContext(), item.size), percent);
                    actionId = R.string.file_transfer_cancel;
                    break;
                case CANCELED:
                    status = string(R.string.file_transfer_canceled);
                    actionId = R.string.file_transfer_retry;
                    break;
                case FAILED:
                    status = string(R.string.file_transfer_failed);
                    if (!TextUtils.isEmpty(item.error)) {
                        status = string(R.string.file_transfer_status_detail, status, item.error);
                    }
                    actionId = R.string.file_transfer_retry;
                    break;
                default:
                    status = completedDetails(item);
                    if (item.canOpen) actionId = R.string.file_transfer_open;
                    break;
            }
            boolean actionable = actionId != 0 && queue != null;
            String actionText = actionable ? string(actionId) : "";
            name.setText(item.name);
            detail.setText(status);
            detail.setVisibility(status.isEmpty() ? View.GONE : View.VISIBLE);
            action.setText(actionText);
            String description = item.name;
            if (item.state == FileTransferQueue.State.COMPLETED) {
                description += "，" + string(R.string.file_transfer_complete);
            }
            if (!status.isEmpty()) description += "，" + status;
            itemView.setContentDescription(description + (actionable ? "，" + actionText : ""));
            itemView.setOnClickListener(actionable ? view -> handleJobAction(item, view) : null);
            itemView.setClickable(actionable);
            action.setVisibility(actionable ? View.VISIBLE : View.GONE);
            progress.setVisibility(item.state == FileTransferQueue.State.TRANSFERRING && item.size >= 0
                    ? View.VISIBLE : View.GONE);
            progress.setProgress(percent);
        }

        private String completedDetails(JobItem item) {
            String timestamp = item.completedAtMillis > 0
                    ? DateUtils.formatDateTime(itemView.getContext(), item.completedAtMillis,
                            DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_YEAR
                                    | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH)
                    : "";
            if (item.size < 0) return timestamp;

            String size = Formatter.formatShortFileSize(itemView.getContext(), item.size);
            return timestamp.isEmpty() ? size : string(R.string.file_transfer_status_detail, timestamp, size);
        }

        private String string(int id) {
            return itemView.getResources().getString(id);
        }

        private String string(int id, Object... args) {
            return itemView.getResources().getString(id, args);
        }
    }

    private void handleJobAction(JobItem item, View view) {
        switch (item.state) {
            case QUEUED:
            case TRANSFERRING:
                queue.cancel(item.job);
                break;
            case FAILED:
            case CANCELED:
                queue.retry(item.job);
                break;
            case COMPLETED:
                if (item.canOpen) openFile.open(item.job, view);
                return;
        }
        update(queue.snapshot());
    }

    private abstract static class Item {
        final long id;
        final int type;

        Item(long id, int type) {
            this.id = id;
            this.type = type;
        }

        abstract boolean sameContents(Item other);
    }

    private static final class ActionItem extends Item {
        final int title;
        final boolean enabled;

        ActionItem(long id, int title, boolean enabled) {
            super(id, ACTION);
            this.title = title;
            this.enabled = enabled;
        }

        @Override boolean sameContents(Item other) {
            return enabled == ((ActionItem) other).enabled;
        }
    }

    private static final class NoteItem extends Item {
        final String text;
        final int title;

        NoteItem(long id, String text, int title) {
            super(id, NOTE);
            this.text = text;
            this.title = title;
        }

        @Override boolean sameContents(Item other) {
            return Objects.equals(text, ((NoteItem) other).text);
        }
    }

    private static final class HeaderItem extends Item {
        final boolean incoming;
        final int count;
        final boolean expanded;
        final boolean canClear;

        HeaderItem(boolean incoming, int count, boolean expanded, boolean canClear) {
            super(incoming ? INCOMING_HEADER : OUTGOING_HEADER, HEADER);
            this.incoming = incoming;
            this.count = count;
            this.expanded = expanded;
            this.canClear = canClear;
        }

        @Override boolean sameContents(Item other) {
            HeaderItem header = (HeaderItem) other;
            return count == header.count && expanded == header.expanded && canClear == header.canClear;
        }
    }

    private static final class JobItem extends Item {
        final FileTransferQueue.Job job;
        final FileTransferQueue.State state;
        final String name;
        final String error;
        final long size;
        final long transferred;
        final long completedAtMillis;
        final boolean canOpen;

        JobItem(long id, FileTransferQueue.Job job) {
            super(id, JOB);
            this.job = job;
            state = job.state;
            name = job.name;
            error = job.error;
            size = job.size;
            transferred = job.transferred;
            completedAtMillis = job.completedAtMillis;
            canOpen = job.incoming && job.receivedUri != null;
        }

        @Override boolean sameContents(Item other) {
            JobItem snapshot = (JobItem) other;
            return state == snapshot.state && size == snapshot.size && transferred == snapshot.transferred
                    && completedAtMillis == snapshot.completedAtMillis && canOpen == snapshot.canOpen
                    && Objects.equals(name, snapshot.name) && Objects.equals(error, snapshot.error);
        }
    }
}
