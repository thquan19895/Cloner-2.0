package app.clonex;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

import java.util.ArrayList;
import java.util.List;

/** Hộp thoại soạn danh sách quy tắc (thay thế văn bản, sửa đổi xem). */
final class RuleDialogs {
    private RuleDialogs() {}

    /**
     * @param hints      gợi ý cho các ô văn bản (quy tắc lưu các ô này trước)
     * @param choiceSets mỗi phần tử là danh sách lựa chọn của một Spinner (quy tắc lưu chỉ số đã chọn sau các ô văn bản)
     */
    static void show(Activity a, String title, List<String[]> rules, String[] hints, String[][] choiceSets, Runnable onChange) {
        AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle(title);
        if (rules.isEmpty()) {
            b.setMessage("Chưa có quy tắc nào.");
        } else {
            String[] items = new String[rules.size()];
            for (int i = 0; i < items.length; i++) items[i] = describe(rules.get(i), hints.length, choiceSets);
            b.setItems(items, (d, which) -> new AlertDialog.Builder(a)
                    .setMessage("Xóa quy tắc này?\n" + items[which])
                    .setPositiveButton("Xóa", (d2, w2) -> {
                        rules.remove(which);
                        onChange.run();
                        show(a, title, rules, hints, choiceSets, onChange);
                    })
                    .setNegativeButton("Giữ", (d2, w2) -> show(a, title, rules, hints, choiceSets, onChange))
                    .show());
        }
        b.setPositiveButton("Thêm", (d, w) -> add(a, title, rules, hints, choiceSets, onChange));
        b.setNegativeButton("Xong", (d, w) -> onChange.run());
        b.show();
    }

    private static void add(Activity a, String title, List<String[]> rules, String[] hints, String[][] choiceSets, Runnable onChange) {
        LinearLayout form = new LinearLayout(a);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(a, 20);
        form.setPadding(pad, Ui.dp(a, 8), pad, 0);
        List<EditText> fields = new ArrayList<>();
        for (String h : hints) {
            EditText e = new EditText(a);
            e.setHint(h);
            e.setInputType(InputType.TYPE_CLASS_TEXT);
            form.addView(e);
            fields.add(e);
        }
        List<Spinner> spinners = new ArrayList<>();
        for (String[] set : choiceSets) {
            Spinner s = new Spinner(a);
            ArrayAdapter<String> ad = new ArrayAdapter<>(a, android.R.layout.simple_spinner_item, set);
            ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            s.setAdapter(ad);
            form.addView(s);
            spinners.add(s);
        }
        new AlertDialog.Builder(a).setTitle("Thêm quy tắc").setView(form)
                .setPositiveButton("Thêm", (d, w) -> {
                    String[] r = new String[hints.length + choiceSets.length];
                    for (int i = 0; i < hints.length; i++) r[i] = fields.get(i).getText().toString();
                    for (int i = 0; i < choiceSets.length; i++) r[hints.length + i] = String.valueOf(spinners.get(i).getSelectedItemPosition());
                    if (!r[0].isEmpty()) rules.add(r);
                    onChange.run();
                    show(a, title, rules, hints, choiceSets, onChange);
                })
                .setNegativeButton("Hủy", (d, w) -> show(a, title, rules, hints, choiceSets, onChange))
                .show();
    }

    private static String describe(String[] r, int nText, String[][] sets) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < nText; i++) {
            if (i > 0) sb.append("  →  ");
            sb.append(r[i].isEmpty() ? "(trống)" : r[i]);
        }
        for (int i = 0; i < sets.length; i++) {
            int idx = 0;
            try { idx = Integer.parseInt(r[nText + i]); } catch (Exception ignored) { }
            sb.append(i == 0 ? "\n[" : " · ").append(sets[i][Math.max(0, Math.min(idx, sets[i].length - 1))]);
            if (i == sets.length - 1) sb.append(']');
        }
        return sb.toString();
    }
}
