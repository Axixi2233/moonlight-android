package com.limelight;

import android.content.ContentProvider;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.UriMatcher;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;

public class PosterContentProvider extends ContentProvider {

    private static final String AUTHORITY_PREFIX = "poster.";
    public static final String PNG_MIME_TYPE = "image/png";
    public static final int APP_ID_PATH_INDEX = 2;
    public static final int COMPUTER_UUID_PATH_INDEX = 1;

    private UriMatcher uriMatcher;
    private static final String BOXART_PATH = "boxart";
    private static final int BOXART_URI_ID = 1;

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (uri == null || uriMatcher.match(uri) != BOXART_URI_ID) {
            throw new FileNotFoundException("Unsupported poster URI");
        }
        return openBoxArtFile(uri, mode);
    }

    public ParcelFileDescriptor openBoxArtFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) {
            throw new UnsupportedOperationException("This provider is only for read mode");
        }
        if (uri == null || getContext() == null) {
            throw new FileNotFoundException();
        }

        File file = resolveBoxArtFile(getContext().getCacheDir(), uri.getPathSegments());
        if (file.isFile()) {
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        throw new FileNotFoundException();
    }

    static File resolveBoxArtFile(File cacheDir, List<String> segments) throws FileNotFoundException {
        if (cacheDir == null || segments == null || segments.size() != 3) {
            throw new FileNotFoundException();
        }
        if (!BOXART_PATH.equals(segments.get(0))) {
            throw new FileNotFoundException();
        }

        String uuid = segments.get(COMPUTER_UUID_PATH_INDEX);
        String appIdSegment = segments.get(APP_ID_PATH_INDEX);
        if (!isSafePathSegment(uuid)) {
            throw new FileNotFoundException();
        }

        final int appId;
        try {
            appId = Integer.parseInt(appIdSegment);
        } catch (NumberFormatException e) {
            throw new FileNotFoundException();
        }

        try {
            File boxartRoot = new File(cacheDir, BOXART_PATH).getCanonicalFile();
            File target = new File(new File(boxartRoot, uuid), appId + ".png").getCanonicalFile();
            String rootPrefix = boxartRoot.getPath() + File.separator;
            if (!target.getPath().startsWith(rootPrefix)) {
                throw new FileNotFoundException();
            }
            return target;
        } catch (IOException e) {
            throw new FileNotFoundException();
        }
    }

    private static boolean isSafePathSegment(String segment) {
        if (segment == null || segment.isEmpty()) {
            return false;
        }
        return !segment.equals(".")
                && !segment.equals("..")
                && !segment.contains("/")
                && !segment.contains("\\")
                && !segment.contains("\0")
                && !segment.contains("..");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("This provider is only for read mode");
    }

    @Override
    public String getType(Uri uri) {
        return PNG_MIME_TYPE;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("This provider is only for read mode");
    }

    @Override
    public boolean onCreate() {
        uriMatcher = new UriMatcher(UriMatcher.NO_MATCH);
        uriMatcher.addURI(getAuthority(getContext()), BOXART_PATH + "/*/#", BOXART_URI_ID);
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        throw new UnsupportedOperationException("This provider doesn't support query");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection,
                      String[] selectionArgs) {
        throw new UnsupportedOperationException("This provider is support read only");
    }

    public static String getAuthority(android.content.Context context) {
        return AUTHORITY_PREFIX + context.getPackageName();
    }

    public static Uri createBoxArtUri(android.content.Context context, String uuid, String appId) {
        return new Uri.Builder()
                .scheme(ContentResolver.SCHEME_CONTENT)
                .authority(getAuthority(context))
                .appendPath(BOXART_PATH)
                .appendPath(uuid)
                .appendPath(appId)
                .build();
    }
}
