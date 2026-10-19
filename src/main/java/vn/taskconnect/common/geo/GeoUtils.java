package vn.taskconnect.common.geo;

import java.math.BigDecimal;

/**
 * Tien ich tinh khoang cach dia ly dung chung giua cac module (vd Task hien khoang cach toi
 * dia diem cong viec o the "Viec cua toi"). Brute-force haversine la du cho quy mo do an,
 * khong can Redis Geo/PostGIS - cung cong thuc voi vn.taskconnect.matching.service.GeoUtils
 * (giu rieng, khong goi cheo module, xem 00-architecture.md) nhung ban nay public de dung
 * duoc tu module khac ngoai Matching.
 */
public final class GeoUtils {

    private static final double EARTH_RADIUS_KM = 6371.0;

    private GeoUtils() {
        // Chi chua static method
    }

    /**
     * Khoang cach haversine giua hai toa do (lat/lng), don vi km. Chinh xac du cho muc dich
     * hien thi (khong can do chinh xac cap GPS trac dia).
     */
    public static double distanceKm(BigDecimal lat1, BigDecimal lng1, BigDecimal lat2, BigDecimal lng2) {
        double lat1Rad = Math.toRadians(lat1.doubleValue());
        double lat2Rad = Math.toRadians(lat2.doubleValue());
        double deltaLat = Math.toRadians(lat2.doubleValue() - lat1.doubleValue());
        double deltaLng = Math.toRadians(lng2.doubleValue() - lng1.doubleValue());

        double a = Math.sin(deltaLat / 2) * Math.sin(deltaLat / 2)
                + Math.cos(lat1Rad) * Math.cos(lat2Rad) * Math.sin(deltaLng / 2) * Math.sin(deltaLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }
}
