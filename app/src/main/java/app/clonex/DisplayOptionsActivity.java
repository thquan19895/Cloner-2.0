package app.clonex;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** "Tùy chọn hiển thị" - bố cục và các mục giống màn hình của App Cloner. */
public class DisplayOptionsActivity extends Activity {
    private static final String[] ROT_NAMES = {"Dọc", "Ngang", "Dọc ngược", "Ngang ngược", "Khóa theo hướng hiện tại"};
    private static final int[] ROT_VALUES = {1, 0, 9, 8, 14};

    private static final String[][] LANGS = {
            {"Tiếng Việt", "vi"}, {"English", "en"}, {"日本語", "ja"}, {"한국어", "ko"}, {"中文 (简体)", "zh-CN"},
            {"中文 (繁體)", "zh-TW"}, {"Español", "es"}, {"Français", "fr"}, {"Deutsch", "de"}, {"Português", "pt"},
            {"Русский", "ru"}, {"Bahasa Indonesia", "id"}, {"ไทย", "th"}, {"العربية", "ar"}, {"हिन्दी", "hi"}};

    private CloneOptions o;
    private final List<Runnable> refreshers = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        o = CloneOptions.current;
        if (o == null) { finish(); return; }

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        add(list, "🔒", "Khóa xoay",
                () -> o.rotation == -2 ? "Không thay đổi" : rotName(o.rotation),
                () -> o.rotation != -2, on -> { if (!on) o.rotation = -2; },
                done -> new AlertDialog.Builder(this).setTitle("Khóa xoay").setItems(ROT_NAMES, (d, i) -> {
                    o.rotation = ROT_VALUES[i];
                    done.run();
                }).show());

        add(list, "🌐", "Ngôn ngữ",
                () -> o.language.isEmpty() ? null : langName(o.language),
                () -> !o.language.isEmpty(), on -> { if (!on) o.language = ""; },
                done -> {
                    String[] names = new String[LANGS.length];
                    for (int i = 0; i < names.length; i++) names[i] = LANGS[i][0] + "  (" + LANGS[i][1] + ")";
                    new AlertDialog.Builder(this).setTitle("Ngôn ngữ của bản sao").setItems(names, (d, i) -> {
                        o.language = LANGS[i][1];
                        done.run();
                    }).show();
                });

        add(list, "☀", "Giữ màn hình bật",
                () -> "Giữ màn hình bật trong khi ứng dụng chạy trước nền. Điều này sẽ ảnh hưởng đến mức tiêu thụ pin của bạn.",
                () -> o.keepScreenOn, on -> o.keepScreenOn = on, null);

        add(list, "🔤", "Thay thế văn bản trên màn hình",
                () -> "Thay thế văn bản tùy ý hiển thị trên màn hình. Không hoạt động cho các trò chơi hoặc lượt xem web."
                        + (o.textRules.isEmpty() ? "" : "\n" + o.textRules.size() + " quy tắc"),
                () -> o.textReplace, on -> o.textReplace = on,
                done -> RuleDialogs.show(this, "Thay thế văn bản", o.textRules,
                        new String[]{"Văn bản cần tìm", "Thay bằng"},
                        new String[][]{{"Khớp toàn bộ", "Có chứa", "Biểu thức chính quy"}},
                        () -> { o.textReplace = !o.textRules.isEmpty(); done.run(); }));

        add(list, "🖼", "Sửa đổi xem",
                () -> "Cho phép tô sáng, hiển thị, ẩn, bật hoặc tắt chế độ xem theo văn bản, lớp hoặc mã định danh. Không hoạt động cho các trò chơi hoặc chế độ xem web."
                        + (o.viewRules.isEmpty() ? "" : "\n" + o.viewRules.size() + " quy tắc"),
                () -> o.viewModify, on -> o.viewModify = on,
                done -> RuleDialogs.show(this, "Sửa đổi xem", o.viewRules,
                        new String[]{"Giá trị cần khớp (id / văn bản / tên lớp)"},
                        new String[][]{{"Theo mã định danh (id)", "Theo văn bản", "Theo lớp"},
                                {"Ẩn (GONE)", "Ẩn giữ chỗ (INVISIBLE)", "Hiện", "Bật", "Tắt", "Tô sáng"}},
                        () -> { o.viewModify = !o.viewRules.isEmpty(); done.run(); }));

        add(list, "▭", "Ứng dụng nổi",
                () -> "Mở bản sao trong cửa sổ nổi khi chạy từ biểu tượng. Cần bật cửa sổ tự do trên thiết bị.",
                () -> o.floatingApp, on -> o.floatingApp = on, null);

        add(list, "▭", "Cửa sổ tự do",
                () -> "Ép mọi màn hình đổi kích thước được và bỏ giới hạn tỉ lệ khung hình để thu phóng tự do.",
                () -> o.freeform, on -> o.freeform = on, null);

        add(list, "⧉", "Hỗ trợ đa cửa sổ",
                () -> "Bật hỗ trợ đa cửa sổ trên các thiết bị Samsung, một số thiết bị LG và Android 7.0.",
                () -> o.multiWindow, on -> o.multiWindow = on, null);

        add(list, "▶", "Đa cửa sổ không tạm dừng",
                () -> "Hữu ích cho chế độ đa cửa sổ trên Android 7.0 khi ứng dụng tạm dừng phát lại video sau khi chọn một cửa sổ khác.",
                () -> o.multiResume, on -> o.multiResume = on, null);

        add(list, "▣", "Hỗ trợ ảnh-trong-ảnh",
                () -> "Bắt đầu chế độ PIP qua thông báo (ví dụ: Android 8.0).",
                () -> o.pip, on -> o.pip = on, null);

        add(list, "✍", "Giả chữ ký gốc (thử nghiệm)",
                () -> "Cố trả về chữ ký của ứng dụng gốc khi bản sao tự kiểm tra chữ ký. Có thể không hoạt động trên Android mới.",
                () -> o.sigSpoof, on -> o.sigSpoof = on, null);

        ScrollView sv = new ScrollView(this);
        sv.addView(list);
        setContentView(Ui.screen(this, "Tùy chọn hiển thị", true, sv));
        refreshAll();
    }

    /**
     * @param configure nếu khác null: chạm khi đang tắt sẽ mở cấu hình; chạm khi đang bật sẽ hỏi chỉnh sửa hay tắt.
     *                  Tham số Runnable là hàm cập nhật lại giao diện sau khi cấu hình xong.
     */
    private void add(LinearLayout list, String icon, String title, Supplier<String> summary, BooleanSupplier isOn,
                     Consumer<Boolean> set, Consumer<Runnable> configure) {
        Ui.Row row = Ui.row(this, icon, title, "", true);
        Runnable refresh = () -> {
            row.sw.setChecked(isOn.getAsBoolean());
            String s = summary.get();
            row.summary.setText(s == null ? "" : s);
            row.summary.setVisibility(s == null || s.isEmpty() ? View.GONE : View.VISIBLE);
        };
        refreshers.add(refresh);
        row.view.setOnClickListener(v -> {
            if (configure == null) {
                set.accept(!isOn.getAsBoolean());
                refresh.run();
            } else if (!isOn.getAsBoolean()) {
                configure.accept(() -> { refresh.run(); });
            } else {
                new AlertDialog.Builder(this).setTitle(title)
                        .setItems(new String[]{"Chỉnh sửa", "Tắt"}, (d, i) -> {
                            if (i == 0) configure.accept(refresh);
                            else { set.accept(false); refresh.run(); }
                        }).show();
            }
        });
        list.addView(row.view);
    }

    private void refreshAll() { for (Runnable r : refreshers) r.run(); }

    private static String rotName(int v) {
        for (int i = 0; i < ROT_VALUES.length; i++) if (ROT_VALUES[i] == v) return ROT_NAMES[i];
        return String.valueOf(v);
    }

    private static String langName(String tag) {
        for (String[] l : LANGS) if (l[1].equals(tag)) return l[0] + " (" + tag + ")";
        return tag;
    }
}
