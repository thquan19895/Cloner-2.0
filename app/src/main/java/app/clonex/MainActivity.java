package app.clonex;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Danh sách ứng dụng đã cài để chọn nhân bản. */
public class MainActivity extends Activity {
    private static final class App { String label, pkg; Drawable icon; }

    private final List<App> all = new ArrayList<>(), shown = new ArrayList<>();
    private BaseAdapter adapter;
    private String query = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        EditText search = new EditText(this);
        search.setHint("Tìm ứng dụng…");
        search.setSingleLine(true);
        search.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int c, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int c, int d) {}
            @Override public void afterTextChanged(Editable s) { query = s.toString(); filter(); }
        });
        body.addView(search);

        ListView lv = new ListView(this);
        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size(); }
            @Override public Object getItem(int i) { return shown.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View v, ViewGroup p) {
                App app = shown.get(i);
                LinearLayout r = new LinearLayout(MainActivity.this);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setPadding(Ui.dp(MainActivity.this, 16), Ui.dp(MainActivity.this, 10), Ui.dp(MainActivity.this, 16), Ui.dp(MainActivity.this, 10));
                ImageView ic = new ImageView(MainActivity.this);
                ic.setImageDrawable(app.icon);
                r.addView(ic, new LinearLayout.LayoutParams(Ui.dp(MainActivity.this, 44), Ui.dp(MainActivity.this, 44)));
                LinearLayout col = new LinearLayout(MainActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                col.setPadding(Ui.dp(MainActivity.this, 16), 0, 0, 0);
                col.addView(Ui.text(MainActivity.this, app.label, 17, Ui.TEXT));
                col.addView(Ui.text(MainActivity.this, app.pkg, 12, Ui.SUB));
                r.addView(col);
                return r;
            }
        };
        lv.setAdapter(adapter);
        lv.setOnItemClickListener((p, v, i, id) -> {
            CloneOptions.current = null;
            startActivity(new Intent(this, OptionsActivity.class).putExtra("pkg", shown.get(i).pkg));
        });
        body.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout root = Ui.screen(this, "Nhân bản ứng dụng", false, body);
        Ui.barAction(this, root, "Bản sao", () -> startActivity(new Intent(this, ClonesActivity.class)));
        Ui.barAction(this, root, "Cài đặt", () -> startActivity(new Intent(this, SetupActivity.class)));
        setContentView(root);

        new Thread(this::load).start();
    }

    private void load() {
        PackageManager pm = getPackageManager();
        List<App> list = new ArrayList<>();
        for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
            if (ai.packageName.equals(getPackageName()) || pm.getLaunchIntentForPackage(ai.packageName) == null) continue;
            App a = new App();
            a.pkg = ai.packageName;
            a.label = String.valueOf(ai.loadLabel(pm));
            a.icon = ai.loadIcon(pm);
            list.add(a);
        }
        list.sort((x, y) -> x.label.compareToIgnoreCase(y.label));
        runOnUiThread(() -> { all.clear(); all.addAll(list); filter(); });
    }

    private void filter() {
        String q = query.toLowerCase(Locale.ROOT).trim();
        shown.clear();
        for (App a : all) if (q.isEmpty() || a.label.toLowerCase(Locale.ROOT).contains(q) || a.pkg.contains(q)) shown.add(a);
        adapter.notifyDataSetChanged();
    }
}
