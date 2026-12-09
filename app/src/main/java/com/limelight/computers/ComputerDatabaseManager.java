package com.limelight.computers;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.security.cert.CertificateEncodingException;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

import com.limelight.LimeLog;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.HostPlatform;
import com.limelight.nvstream.http.NvHTTP;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.json.JSONException;
import org.json.JSONObject;

public class ComputerDatabaseManager {
    public static final String COMPUTER_DB_NAME = "computers4.db";
    private static final String COMPUTER_TABLE_NAME = "Computers";
    private static final String COMPUTER_UUID_COLUMN_NAME = "UUID";
    private static final String COMPUTER_NAME_COLUMN_NAME = "ComputerName";
    private static final String ADDRESSES_COLUMN_NAME = "Addresses";
    private interface AddressFields {
        String LOCAL = "local";
        String REMOTE = "remote";
        String MANUAL = "manual";
        String IPv6 = "ipv6";
        String HISTORY = "manualHistory";
        String PREFERRED = "preferred";
        String STARCORE_PLATFORM = "starCorePlatform";
        String STARCORE_VERSION = "starCoreVersion";

        String ADDRESS = "address";
        String PORT = "port";
    }

    private static final String MAC_ADDRESS_COLUMN_NAME = "MacAddress";
    private static final String SERVER_CERT_COLUMN_NAME = "ServerCert";

    private SQLiteDatabase computerDb;

    public ComputerDatabaseManager(Context c) {
        try {
            // Create or open an existing DB
            computerDb = c.openOrCreateDatabase(COMPUTER_DB_NAME, 0, null);
        } catch (SQLiteException e) {
            // Delete the DB and try again
            c.deleteDatabase(COMPUTER_DB_NAME);
            computerDb = c.openOrCreateDatabase(COMPUTER_DB_NAME, 0, null);
        }
        initializeDb(c);
    }

    public ComputerDatabaseManager(Context context, File file){
        computerDb=SQLiteDatabase.openDatabase(file.getPath(),
                null, SQLiteDatabase.OPEN_READONLY);
    }


    public void close() {
        computerDb.close();
    }

    private void initializeDb(Context c) {
        createComputerTable();

        // Move all computers from the old DB (if any) to the new one
        List<ComputerDetails> oldComputers = LegacyDatabaseReader.migrateAllComputers(c);
        for (ComputerDetails computer : oldComputers) {
            updateComputer(computer);
        }
        oldComputers = LegacyDatabaseReader2.migrateAllComputers(c);
        for (ComputerDetails computer : oldComputers) {
            updateComputer(computer);
        }
        oldComputers = LegacyDatabaseReader3.migrateAllComputers(c);
        for (ComputerDetails computer : oldComputers) {
            updateComputer(computer);
        }
    }

    private void createComputerTable() {
        // Create tables if they aren't already there
        computerDb.execSQL(String.format((Locale)null,
                "CREATE TABLE IF NOT EXISTS %s(%s TEXT PRIMARY KEY, %s TEXT NOT NULL, %s TEXT NOT NULL, %s TEXT, %s TEXT)",
                COMPUTER_TABLE_NAME, COMPUTER_UUID_COLUMN_NAME, COMPUTER_NAME_COLUMN_NAME,
                ADDRESSES_COLUMN_NAME, MAC_ADDRESS_COLUMN_NAME, SERVER_CERT_COLUMN_NAME));

    }

    private ComputerDatabaseManager(SQLiteDatabase database) {
        computerDb = database;
    }

    /** Build a standalone database rather than copying a live SQLite/WAL file. */
    public void writeBackup(File destination) throws IOException {
        ComputerDatabaseManager snapshot = new ComputerDatabaseManager(
                SQLiteDatabase.openOrCreateDatabase(destination, null));
        try {
            snapshot.createComputerTable();
            snapshot.restoreComputers(getAllComputers());
        } finally {
            snapshot.close();
        }
    }

    public void restoreComputers(List<ComputerDetails> computers) throws IOException {
        computerDb.beginTransaction();
        try {
            for (ComputerDetails computer : computers) {
                if (!updateComputer(computer)) {
                    throw new IOException("Failed to restore host database");
                }
            }
            computerDb.setTransactionSuccessful();
        } finally {
            computerDb.endTransaction();
        }
    }

    public void deleteComputer(ComputerDetails details) {
        computerDb.delete(COMPUTER_TABLE_NAME, COMPUTER_UUID_COLUMN_NAME+"=?", new String[]{details.uuid});
    }

    public static JSONObject tupleToJson(ComputerDetails.AddressTuple tuple) throws JSONException {
        if (tuple == null) {
            return null;
        }

        JSONObject json = new JSONObject();
        json.put(AddressFields.ADDRESS, tuple.address);
        json.put(AddressFields.PORT, tuple.port);

        return json;
    }

    public static ComputerDetails.AddressTuple tupleFromJson(JSONObject json, String name) throws JSONException {
        if (!json.has(name) || json.isNull(name)) {
            return null;
        }

        JSONObject address = json.getJSONObject(name);
        return new ComputerDetails.AddressTuple(
                address.getString(AddressFields.ADDRESS), address.getInt(AddressFields.PORT));
    }

    private static JsonObject tupleToGson(ComputerDetails.AddressTuple tuple) {
        if (tuple == null) {
            return null;
        }
        JsonObject json = new JsonObject();
        json.addProperty(AddressFields.ADDRESS, tuple.address);
        json.addProperty(AddressFields.PORT, tuple.port);
        return json;
    }

    private static ComputerDetails.AddressTuple tupleFromGson(JsonObject json, String name) {
        JsonElement element = json.get(name);
        if (element == null || !element.isJsonObject()) {
            return null;
        }
        JsonObject address = element.getAsJsonObject();
        return new ComputerDetails.AddressTuple(
                address.get(AddressFields.ADDRESS).getAsString(),
                address.get(AddressFields.PORT).getAsInt());
    }

    private static String optionalString(JsonObject json, String name) {
        JsonElement element = json.get(name);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return null;
        }
        return element.getAsString();
    }

    static JsonObject serializeAddressesJson(ComputerDetails details) {
        JsonObject addresses = new JsonObject();
        if (details.localAddress != null) {
            addresses.add(AddressFields.LOCAL, tupleToGson(details.localAddress));
        }
        if (details.remoteAddress != null) {
            addresses.add(AddressFields.REMOTE, tupleToGson(details.remoteAddress));
        }
        if (details.manualAddress != null) {
            addresses.add(AddressFields.MANUAL, tupleToGson(details.manualAddress));
        }
        if (details.ipv6Address != null) {
            addresses.add(AddressFields.IPv6, tupleToGson(details.ipv6Address));
        }
        if (details.preferredAddress != null) {
            addresses.add(AddressFields.PREFERRED, tupleToGson(details.preferredAddress));
        }
        details.rememberManualAddress(details.manualAddress);
        JsonArray history = new JsonArray();
        for (ComputerDetails.AddressTuple address : details.getManualAddressHistory()) {
            history.add(tupleToGson(address));
        }
        addresses.add(AddressFields.HISTORY, history);
        if (details.getHostPlatform() != HostPlatform.UNKNOWN) {
            addresses.addProperty(AddressFields.STARCORE_PLATFORM, details.getHostPlatform().getWireValue());
        }
        if (details.isStarCoreHost()) {
            addresses.addProperty(AddressFields.STARCORE_VERSION, details.starCoreVersion.trim());
        }
        return addresses;
    }

    static void deserializeAddressesJson(String jsonText, ComputerDetails details) {
        JsonElement parsed = JsonParser.parseString(jsonText);
        if (!parsed.isJsonObject()) {
            throw new JsonParseException("Addresses column must be a JSON object");
        }
        JsonObject addresses = parsed.getAsJsonObject();
        details.localAddress = tupleFromGson(addresses, AddressFields.LOCAL);
        details.remoteAddress = tupleFromGson(addresses, AddressFields.REMOTE);
        details.manualAddress = tupleFromGson(addresses, AddressFields.MANUAL);
        details.ipv6Address = tupleFromGson(addresses, AddressFields.IPv6);
        details.preferredAddress = tupleFromGson(addresses, AddressFields.PREFERRED);
        JsonElement historyElement = addresses.get(AddressFields.HISTORY);
        if (historyElement != null && historyElement.isJsonArray()) {
            JsonArray history = historyElement.getAsJsonArray();
            for (int i = 0; i < history.size(); i++) {
                JsonElement item = history.get(i);
                if (item != null && item.isJsonObject()) {
                    JsonObject address = item.getAsJsonObject();
                    details.rememberManualAddress(new ComputerDetails.AddressTuple(
                            address.get(AddressFields.ADDRESS).getAsString(),
                            address.get(AddressFields.PORT).getAsInt()));
                }
            }
        }
        // Seed older installations with the last manually added address.
        details.rememberManualAddress(details.manualAddress);

        details.hostPlatform = HostPlatform.fromWireValue(
                optionalString(addresses, AddressFields.STARCORE_PLATFORM));
        String version = optionalString(addresses, AddressFields.STARCORE_VERSION);
        if (version != null) {
            version = version.trim();
        }
        details.starCoreVersion = (version == null || version.isEmpty()) ? null : version;
    }

    public boolean updateComputer(ComputerDetails details) {
        ContentValues values = new ContentValues();
        values.put(COMPUTER_UUID_COLUMN_NAME, details.uuid);
        values.put(COMPUTER_NAME_COLUMN_NAME, details.name);

        values.put(ADDRESSES_COLUMN_NAME, serializeAddressesJson(details).toString());

        values.put(MAC_ADDRESS_COLUMN_NAME, details.macAddress);
        try {
            if (details.serverCert != null) {
                values.put(SERVER_CERT_COLUMN_NAME, details.serverCert.getEncoded());
            }
            else {
                values.put(SERVER_CERT_COLUMN_NAME, (byte[])null);
            }
        } catch (CertificateEncodingException e) {
            values.put(SERVER_CERT_COLUMN_NAME, (byte[])null);
            e.printStackTrace();
        }
        return -1 != computerDb.insertWithOnConflict(COMPUTER_TABLE_NAME, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    private ComputerDetails getComputerFromCursor(Cursor c) {
        ComputerDetails details = new ComputerDetails();

        details.uuid = c.getString(0);
        details.name = c.getString(1);
        try {
            deserializeAddressesJson(c.getString(2), details);
        } catch (RuntimeException e) {
            throw e;
        }

        // External port is persisted in the remote address field
        if (details.remoteAddress != null) {
            details.externalPort = details.remoteAddress.port;
        }
        else {
            details.externalPort = NvHTTP.DEFAULT_HTTP_PORT;
        }

        details.macAddress = c.getString(3);

        try {
            byte[] derCertData = c.getBlob(4);

            if (derCertData != null) {
                details.serverCert = (X509Certificate) CertificateFactory.getInstance("X.509")
                        .generateCertificate(new ByteArrayInputStream(derCertData));
            }
        } catch (CertificateException e) {
            e.printStackTrace();
        }

        // This signifies we don't have dynamic state (like pair state)
        details.state = ComputerDetails.State.UNKNOWN;

        return details;
    }

    public List<ComputerDetails> getAllComputers() {
        try (final Cursor c = computerDb.rawQuery("SELECT * FROM "+COMPUTER_TABLE_NAME, null)) {
            LinkedList<ComputerDetails> computerList = new LinkedList<>();
            while (c.moveToNext()) {
                computerList.add(getComputerFromCursor(c));
            }
            return computerList;
        }
    }

    /**
     * Get a computer by name
     * NOTE: It is perfectly valid for multiple computers to have the same name,
     * this function will only return the first one it finds.
     * Consider using getComputerByUUID instead.
     * @param name The name of the computer
     * @see ComputerDatabaseManager#getComputerByUUID(String) for alternative.
     * @return The computer details, or null if no computer with that name exists
     */
    public ComputerDetails getComputerByName(String name) {
        try (final Cursor c = computerDb.query(
                COMPUTER_TABLE_NAME, null, COMPUTER_NAME_COLUMN_NAME+"=?",
                new String[]{ name }, null, null, null)
        ) {
            if (!c.moveToFirst()) {
                // No matching computer
                return null;
            }

            return getComputerFromCursor(c);
        }
    }

    /**
     * Get a computer by UUID
     * @param uuid The UUID of the computer
     * @see ComputerDatabaseManager#getComputerByName(String) for alternative.
     * @return The computer details, or null if no computer with that UUID exists
     */
    public ComputerDetails getComputerByUUID(String uuid) {
        try (final Cursor c = computerDb.query(
                COMPUTER_TABLE_NAME, null, COMPUTER_UUID_COLUMN_NAME+"=?",
                new String[]{ uuid }, null, null, null)
        ) {
            if (!c.moveToFirst()) {
                // No matching computer
                return null;
            }

            return getComputerFromCursor(c);
        }
    }
}
