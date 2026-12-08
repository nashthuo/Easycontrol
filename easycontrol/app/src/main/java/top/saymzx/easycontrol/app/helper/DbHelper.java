package top.saymzx.easycontrol.app.helper;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;

import top.saymzx.easycontrol.app.entity.Device;

public class DbHelper extends SQLiteOpenHelper {
  private static final String TABLE = "DevicesDb";
  private static final int VERSION = 5;

  public DbHelper(Context context) {
    super(context, "app.db", null, VERSION);
  }

  @Override
  public void onCreate(SQLiteDatabase db) {
    db.execSQL("CREATE TABLE " + TABLE + " (id INTEGER PRIMARY KEY AUTOINCREMENT,"
      + " name TEXT, address TEXT, isAudio INTEGER, maxSize INTEGER, maxFps INTEGER,"
      + " maxVideoBit INTEGER, setResolution INTEGER, fallbackAddress TEXT NOT NULL DEFAULT '',"
      + " appPackage TEXT NOT NULL DEFAULT '', serial TEXT NOT NULL DEFAULT '',"
      + " lastAddress TEXT NOT NULL DEFAULT '', lastGateway TEXT NOT NULL DEFAULT '')");
  }

  @Override
  public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    if (oldVersion < 2)
      db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN fallbackAddress TEXT NOT NULL DEFAULT ''");
    if (oldVersion < 3)
      db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN appPackage TEXT NOT NULL DEFAULT ''");
    // Versions 4 and 5 only add columns, so every saved row is kept.
    if (oldVersion < 4) {
      db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN serial TEXT NOT NULL DEFAULT ''");
      db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN lastAddress TEXT NOT NULL DEFAULT ''");
    }
    if (oldVersion < 5)
      db.execSQL("ALTER TABLE " + TABLE + " ADD COLUMN lastGateway TEXT NOT NULL DEFAULT ''");
  }

  public ArrayList<Device> getAll() {
    ArrayList<Device> devices = new ArrayList<>();
    try (Cursor cursor = getReadableDatabase().query(TABLE, null, null, null, null, null, null)) {
      while (cursor.moveToNext()) devices.add(getDeviceFromCursor(cursor));
    }
    return devices;
  }

  public Device getById(int id) {
    try (Cursor cursor = getReadableDatabase().query(TABLE, null, "id = ?",
      new String[]{String.valueOf(id)}, null, null, null)) {
      return cursor.moveToFirst() ? getDeviceFromCursor(cursor) : null;
    }
  }

  public void insert(Device device) {
    getWritableDatabase().insert(TABLE, null, getValues(device));
  }

  public void update(Device device) {
    getWritableDatabase().update(TABLE, getValues(device), "id = ?", new String[]{String.valueOf(device.id)});
  }

  // Targeted write of what the address finder learned, in one update. A full update() from the
  // edit dialog must not erase these, and this must not touch the other columns. It writes only
  // while the row still has the two addresses the connection used: after an edit to another phone,
  // a late connection to the old phone changes nothing. True when the row was written.
  public boolean saveDiscovery(int id, String address, String fallbackAddress, String serial,
                               String lastAddress, String lastGateway) {
    ContentValues values = new ContentValues();
    values.put("serial", serial);
    values.put("lastAddress", lastAddress);
    values.put("lastGateway", lastGateway);
    return getWritableDatabase().update(TABLE, values,
      "id = ? AND IFNULL(address, '') = ? AND IFNULL(fallbackAddress, '') = ?",
      new String[]{String.valueOf(id), address == null ? "" : address,
        fallbackAddress == null ? "" : fallbackAddress}) == 1;
  }

  public void delete(Device device) {
    getWritableDatabase().delete(TABLE, "id = ?", new String[]{String.valueOf(device.id)});
  }

  private ContentValues getValues(Device device) {
    ContentValues values = new ContentValues();
    values.put("name", device.name);
    values.put("isAudio", device.isAudio);
    values.put("address", device.address);
    values.put("fallbackAddress", device.fallbackAddress);
    values.put("appPackage", device.appPackage);
    values.put("serial", device.serial);
    values.put("lastAddress", device.lastAddress);
    values.put("lastGateway", device.lastGateway);
    values.put("maxSize", device.maxSize);
    values.put("maxFps", device.maxFps);
    values.put("maxVideoBit", device.maxVideoBit);
    values.put("setResolution", device.setResolution);
    return values;
  }

  private Device getDeviceFromCursor(Cursor cursor) {
    String address = cursor.getString(cursor.getColumnIndexOrThrow("address"));
    Device device = new Device(
      cursor.getInt(cursor.getColumnIndexOrThrow("id")),
      cursor.getString(cursor.getColumnIndexOrThrow("name")),
      address == null ? "" : address,
      cursor.getString(cursor.getColumnIndexOrThrow("fallbackAddress")),
      cursor.getInt(cursor.getColumnIndexOrThrow("isAudio")) == 1,
      cursor.getInt(cursor.getColumnIndexOrThrow("maxSize")),
      cursor.getInt(cursor.getColumnIndexOrThrow("maxFps")),
      cursor.getInt(cursor.getColumnIndexOrThrow("maxVideoBit")),
      cursor.getInt(cursor.getColumnIndexOrThrow("setResolution")) == 1);
    device.appPackage = cursor.getString(cursor.getColumnIndexOrThrow("appPackage"));
    device.serial = cursor.getString(cursor.getColumnIndexOrThrow("serial"));
    device.lastAddress = cursor.getString(cursor.getColumnIndexOrThrow("lastAddress"));
    device.lastGateway = cursor.getString(cursor.getColumnIndexOrThrow("lastGateway"));
    return device;
  }
}
