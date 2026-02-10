package com.example.airpodsforandroid;

import android.os.Parcel;
import android.os.Parcelable;

public class BatteryData implements Parcelable {
    public int left = -1;
    public int right = -1;
    public int caseLevel = -1;
    public int overall = -1;
    public boolean connected = false;
    public boolean fromGatt = false;
    public String deviceName = "Unknown";
    public String address = "";
    public long timestamp = 0L;

    public BatteryData() {
    }

    protected BatteryData(Parcel in) {
        left = in.readInt();
        right = in.readInt();
        caseLevel = in.readInt();
        overall = in.readInt();
        connected = in.readByte() != 0;
        fromGatt = in.readByte() != 0;
        deviceName = in.readString();
        address = in.readString();
        timestamp = in.readLong();
    }

    public static final Creator<BatteryData> CREATOR = new Creator<BatteryData>() {
        @Override
        public BatteryData createFromParcel(Parcel in) {
            return new BatteryData(in);
        }

        @Override
        public BatteryData[] newArray(int size) {
            return new BatteryData[size];
        }
    };

    public boolean hasAnyLevel() {
        return left >= 0 || right >= 0 || caseLevel >= 0 || overall >= 0;
    }

    public String formatLevel(int level) {
        return level >= 0 ? (level + "%") : "--";
    }

    @Override
    public int describeContents() {
        return 0;
    }

    @Override
    public void writeToParcel(Parcel dest, int flags) {
        dest.writeInt(left);
        dest.writeInt(right);
        dest.writeInt(caseLevel);
        dest.writeInt(overall);
        dest.writeByte((byte) (connected ? 1 : 0));
        dest.writeByte((byte) (fromGatt ? 1 : 0));
        dest.writeString(deviceName);
        dest.writeString(address);
        dest.writeLong(timestamp);
    }
}
