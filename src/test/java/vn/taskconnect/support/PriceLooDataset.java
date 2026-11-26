package vn.taskconnect.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Tap du lieu gia da chot dung cho phep danh gia leave-one-out cua goi y gia, cung voi ma tran
 * cosine do duoc tu mo hinh embedding that.
 *
 * <p><b>Nguon du lieu.</b> File {@code paper/price-loo-dataset.csv} duoc trich nguyen van tu
 * migration {@code V41__seed_demo_task_price_history.sql} ($40$ task = $8$ task x $5$ category,
 * moi task mot dong {@code task_price_history} da duoc dong y). Day la du lieu SEED do nhom tu
 * viet, KHONG phai gia thi truong that - moi ket luan rut ra tu no chi noi ve hanh vi cua thuat
 * toan tren tap nay, khong noi ve do chinh xac tren thi truong (xem muc Han che cua bai bao).
 *
 * <p><b>Ma tran cosine.</b> File {@code paper/price-loo-cosine.csv} la ket qua goi THAT
 * {@code gemini-embedding-001} mot lan cho $40$ van ban tren, roi tinh cosine tung doi. Snapshot
 * nay duoc commit de phep danh gia chay lai duoc ma khong ton quota va khong can mang. Sinh lai
 * bang {@code PriceLooCosineSnapshotTest} khi doi tap du lieu hoac doi mo hinh.
 */
public final class PriceLooDataset {

    private static final String DATASET_RESOURCE = "paper/price-loo-dataset.csv";
    private static final String COSINE_RESOURCE = "paper/price-loo-cosine.csv";

    private final List<Entry> entries;

    private PriceLooDataset(List<Entry> entries) {
        this.entries = entries;
    }

    /** Doc tap du lieu tu classpath. Nem UncheckedIOException neu thieu file - day la loi cau hinh test. */
    public static PriceLooDataset load() {
        List<String[]> rows = readCsv(DATASET_RESOURCE);
        List<Entry> entries = new ArrayList<>();
        for (String[] row : rows) {
            entries.add(new Entry(Integer.parseInt(row[0]), Integer.parseInt(row[1]), row[2], row[3],
                    Long.parseLong(row[4])));
        }
        return new PriceLooDataset(List.copyOf(entries));
    }

    public List<Entry> entries() {
        return entries;
    }

    /**
     * Ma tran cosine da do san, {@code matrix[i][j]} la cosine giua van ban cua ban ghi thu
     * {@code i} va thu {@code j} theo dung thu tu trong {@link #entries()}. Tra ve rong neu
     * snapshot chua duoc sinh.
     */
    public Optional<double[][]> loadCosineMatrix() {
        if (PriceLooDataset.class.getClassLoader().getResource(COSINE_RESOURCE) == null) {
            return Optional.empty();
        }
        List<String[]> rows = readCsv(COSINE_RESOURCE);
        int size = entries.size();
        if (rows.size() != size) {
            throw new IllegalStateException("Ma tran cosine co " + rows.size() + " dong nhung tap du lieu co "
                    + size + " ban ghi - sinh lai snapshot bang PriceLooCosineSnapshotTest");
        }
        double[][] matrix = new double[size][size];
        for (int i = 0; i < size; i++) {
            String[] row = rows.get(i);
            for (int j = 0; j < size; j++) {
                // Cot 0 la task_no, cac cot sau la cosine voi tung ban ghi.
                matrix[i][j] = Double.parseDouble(row[j + 1]);
            }
        }
        return Optional.of(matrix);
    }

    /** Duong dan file snapshot trong cay nguon, de test sinh snapshot ghi vao dung cho commit duoc. */
    public static Path cosineSnapshotSourcePath() {
        return Paths.get("src", "test", "resources", "paper", "price-loo-cosine.csv");
    }

    /** Ten resource cua snapshot, dung trong thong bao huong dan khi snapshot chua co. */
    public static String cosineSnapshotResourceName() {
        return COSINE_RESOURCE;
    }

    /** Doc CSV (bo dong tieu de), ho tro o duoc boc trong dau ngoac kep co chua dau phay. */
    private static List<String[]> readCsv(String resource) {
        try (InputStream input = PriceLooDataset.class.getClassLoader().getResourceAsStream(resource)) {
            if (input == null) {
                throw new IllegalStateException("Khong tim thay resource " + resource);
            }
            List<String> lines = new ArrayList<>(
                    List.of(new String(input.readAllBytes(), StandardCharsets.UTF_8).split("\\R")));
            lines.removeIf(String::isBlank);
            lines.remove(0);
            List<String[]> rows = new ArrayList<>();
            for (String line : lines) {
                rows.add(splitCsvLine(line));
            }
            return rows;
        } catch (IOException ex) {
            throw new UncheckedIOException("Khong doc duoc " + resource, ex);
        }
    }

    private static String[] splitCsvLine(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    cell.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                cells.add(cell.toString());
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        cells.add(cell.toString());
        return cells.toArray(new String[0]);
    }

    /** Ghi ma tran cosine ra file, moi dong la {@code task_no} roi den cac gia tri cosine. */
    public static void writeCosineSnapshot(Path target, List<Entry> entries, double[][] matrix) {
        List<String> lines = new ArrayList<>();
        StringBuilder header = new StringBuilder("task_no");
        for (Entry entry : entries) {
            header.append(",t").append(entry.taskNo());
        }
        lines.add(header.toString());
        for (int i = 0; i < entries.size(); i++) {
            StringBuilder row = new StringBuilder(String.valueOf(entries.get(i).taskNo()));
            for (int j = 0; j < entries.size(); j++) {
                row.append(',').append(String.format("%.6f", matrix[i][j]));
            }
            lines.add(row.toString());
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, lines, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException("Khong ghi duoc snapshot cosine " + target, ex);
        }
    }

    /**
     * Mot ban ghi gia da chot.
     *
     * @param taskNo so thu tu task trong migration seed (cung la dinh danh trong CSV ket qua)
     * @param categoryNo so thu tu category trong seed ($1..5$)
     * @param title tieu de task
     * @param description mo ta task
     * @param amount so tien da chot, dong
     */
    public record Entry(int taskNo, int categoryNo, String title, String description, long amount) {

        /** Van ban dua vao mo hinh embedding - phai GIONG HET cach ghep trong TaskPriceSuggestionService. */
        public String embeddingText() {
            return title + ". " + description;
        }
    }
}
