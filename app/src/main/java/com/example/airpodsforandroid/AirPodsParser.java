package com.example.airpodsforandroid;

import android.bluetooth.le.ScanRecord;
import android.util.SparseArray;

public class AirPodsParser {
    private static final int APPLE_ID = 0x004C;
    // Proximity Pairing payload signature observed for AirPods Pro (2nd gen).
    private static final int AIRPODS_PREFIX_1 = 0x07;
    private static final int AIRPODS_PREFIX_2 = 0x19;
    private static final int AIRPODS_PREFIX_3 = 0x07;
    private static final int MODEL_AIRPODS_PRO_2 = 0x14;
    private static final int MODEL_SUFFIX_20 = 0x20;

    public static boolean isLikelyAirPods(ScanRecord record, String deviceName) {
        if (deviceName != null && deviceName.toLowerCase().contains("airpods")) {
            return true;
        }
        if (record == null) {
            return false;
        }
        SparseArray<byte[]> msd = record.getManufacturerSpecificData();
        return msd != null && msd.get(APPLE_ID) != null;
    }

    public static boolean isAirPodsPro2(ScanRecord record, String deviceName) {
        if (isAirPodsPro2Name(deviceName)) {
            return true;
        }
        if (record == null) {
            return false;
        }
        SparseArray<byte[]> msd = record.getManufacturerSpecificData();
        if (msd == null) {
            return false;
        }
        byte[] data = msd.get(APPLE_ID);
        if (data == null || data.length < 5) {
            return false;
        }
        // Expected header: 07 19 07 14 20 ... for AirPods Pro (2nd gen).
        return (data[0] & 0xFF) == AIRPODS_PREFIX_1
                && (data[1] & 0xFF) == AIRPODS_PREFIX_2
                && (data[2] & 0xFF) == AIRPODS_PREFIX_3
                && (data[3] & 0xFF) == MODEL_AIRPODS_PRO_2
                && (data[4] & 0xFF) == MODEL_SUFFIX_20;
    }

    public static boolean isAirPodsPro2Name(String deviceName) {
        if (deviceName == null) {
            return false;
        }
        String lower = deviceName.toLowerCase();
        return lower.contains("airpods pro") || lower.contains("airpods pro 2");
    }

    public static BatteryData parseBattery(ScanRecord record, BatteryData current) {
        if (record == null) {
            return current;
        }
        SparseArray<byte[]> msd = record.getManufacturerSpecificData();
        if (msd == null) {
            return current;
        }
        byte[] data = msd.get(APPLE_ID);
        if (data == null || data.length < 8) {
            return current;
        }

        // Commonly observed AirPods manufacturer format uses nibbles for battery levels.
        // The format varies by model; this is best-effort and may not work for all devices.
        int lr = data[6] & 0xFF;
        int cr = data[7] & 0xFF;
        int leftNib = (lr >> 4) & 0x0F;
        int rightNib = lr & 0x0F;
        int caseNib = (cr >> 4) & 0x0F;

        int left = nibbleToPercent(leftNib);
        int right = nibbleToPercent(rightNib);
        int caseLevel = nibbleToPercent(caseNib);

        BatteryData updated = current != null ? current : new BatteryData();
        if (left >= 0) {
            updated.left = left;
        }
        if (right >= 0) {
            updated.right = right;
        }
        if (caseLevel >= 0) {
            updated.caseLevel = caseLevel;
        }
        updated.fromGatt = false;
        return updated;
    }

    private static int nibbleToPercent(int nibble) {
        if (nibble == 0x0F) {
            return -1;
        }
        int percent = nibble * 10;
        if (percent > 100) {
            percent = 100;
        }
        return percent;
    }
}
