package vn.taskconnect.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Ghi so lieu do duoc tu cac test "sweep" (quet tham so) ra file CSV trong target/paper-data/ va
 * in dong thoi ra stdout, de lay so that dua vao bieu do cua bai bao.
 *
 * <p>Day KHONG phai test, chi la tien ich ghi file. Cac test dung no van phai tu assert hanh vi
 * cua minh - file CSV chi la san pham phu de doc bang mat/ve bieu do, khong phai bang chung dung
 * sai. Co y khong ghi vao src/ de khong lan vao ma nguon va bi xoa cung target khi mvn clean.
 */
public final class PaperDataCsv {

    private static final Path OUTPUT_DIR = Paths.get("target", "paper-data");

    private PaperDataCsv() {
        // Chi chua static method
    }

    /**
     * Ghi mot bang so lieu ra {@code target/paper-data/<fileName>} va in ra stdout. Moi phan tu
     * cua {@code rows} la mot dong CSV da ghep san (khong escape gi them - cac test chi ghi so va
     * dinh danh ASCII, khong co dau phay trong o).
     *
     * @param fileName ten file, vi du {@code price-threshold-sweep.csv}
     * @param header dong tieu de CSV, vi du {@code threshold,passed}
     * @param rows cac dong du lieu, moi dong da ghep bang dau phay
     */
    public static void write(String fileName, String header, List<String> rows) {
        List<String> lines = new ArrayList<>();
        lines.add(header);
        lines.addAll(rows);
        try {
            Files.createDirectories(OUTPUT_DIR);
            Path target = OUTPUT_DIR.resolve(fileName);
            Files.write(target, lines, StandardCharsets.UTF_8);
            System.out.println("[paper-data] " + target.toAbsolutePath());
        } catch (IOException ex) {
            // Khong lam test fail chi vi khong ghi duoc file phu - van in du lieu ra stdout de
            // doc tay, con phan assert cua test khong phu thuoc vao file nay.
            throw new UncheckedIOException("Khong ghi duoc file so lieu " + fileName, ex);
        }
        for (String line : lines) {
            System.out.println("[paper-data] " + fileName + " | " + line);
        }
    }

    /**
     * Tao mot vector don vi {@code dimension} chieu co cosine similarity DUNG BANG
     * {@code cosine} so voi vector truc {@link #axisVector(int)}, bang cach dat thanh phan
     * {@code cosine} o chieu 0 va {@code sqrt(1 - cosine^2)} o chieu {@code orthogonalAxis}.
     *
     * <p>Dung de dieu khien chinh xac diem tuong dong trong test, thay cho viec goi Gemini that:
     * cosine la mot gia tri biet truoc nen ket qua test tat dinh va lap lai duoc.
     *
     * @param cosine gia tri cosine mong muon, trong [0, 1]
     * @param orthogonalAxis chieu dung de chua phan vuong goc, phai >= 1 va < dimension; moi
     *                       ung vien nen dung mot chieu khac nhau de cac vector khac nhau that
     * @param dimension so chieu cua vector
     */
    public static float[] vectorWithCosine(double cosine, int orthogonalAxis, int dimension) {
        if (orthogonalAxis < 1 || orthogonalAxis >= dimension) {
            throw new IllegalArgumentException("orthogonalAxis phai nam trong [1, dimension)");
        }
        float[] vector = new float[dimension];
        vector[0] = (float) cosine;
        vector[orthogonalAxis] = (float) Math.sqrt(1.0 - cosine * cosine);
        return vector;
    }

    /** Vector truc (1, 0, 0, ...) dung lam moc de {@link #vectorWithCosine} tinh cosine so voi no. */
    public static float[] axisVector(int dimension) {
        float[] vector = new float[dimension];
        vector[0] = 1.0f;
        return vector;
    }
}
