package app.clonex;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Các bản sao đã tạo: mở, mở cửa sổ nổi, sửa & cập nhật, gỡ. */
public class ClonesActivity extends Activity {
    private final List<CloneOptions> items = new ArrayList<>();
    private BaseAdapter adapter;
    private int slot;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ListView lv = new ListView(this);
        adapter = new BaseAdapter() {
            @Override public int getCount() { return items.size(); }
            @Override public Object getItem(int i) { return items.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View v, ViewGroup p) {
                CloneOptions o = items.get(i);
                LinearLayout col = new LinearLayout(ClonesActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                int pad = Ui.dp(ClonesActivity.this, 16);
                col.setPadding(pad, Ui.dp(ClonesActivity.this, 12), pad, Ui.dp(ClonesActivity.this, 12));
                col.addView(Ui.text(ClonesActivity.this, o.label, 17, Ui.TEXT));
                col.addView(Ui.text(ClonesActivity.this, o.newPackage(), 12, Ui.SUB));
                return col;
            }
        };
        lv.setAdapter(adapter);
        lv.setOnItemClickListener((p, v, i, id) -> menu(items.get(i)));
        setContentView(Ui.screen(this, "Bản sao của tôi", true, lv));
    }

    @Override
    protected void onResume() {
        super.onResume();
        items.clear();
        items.addAll(CloneRegistry.installedClones(this));
        adapter.notifyDataSetChanged();
        if (items.isEmpty()) Toast.makeText(this, "Chưa có bản sao nào được cài", Toast.LENGTH_SHORT).show();
    }

    private void menu(CloneOptions o) {
        new AlertDialog.Builder(this).setTitle(o.label)
                .setItems(new String[]{"Mở", "Mở trong cửa sổ nổi", "Sửa & cập nhật", "Gỡ cài đặt"}, (d, i) -> {
                    switch (i) {
                        case 0: {
                            Intent li = getPackageManager().getLaunchIntentForPackage(o.newPackage());
                            if (li != null) startActivity(li);
                            break;
                        }
                        case 1:
                            if (!FreeformLauncher.launch(this, o.newPackage(), slot++))
                                Toast.makeText(this, "Không mở được", Toast.LENGTH_SHORT).show();
                            break;
                        case 2:
                            CloneOptions.current = o;
                            startActivity(new Intent(this, OptionsActivity.class));
                            break;
                        default:
                            startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + o.newPackage())));
                    }
                }).show();
    }
}
