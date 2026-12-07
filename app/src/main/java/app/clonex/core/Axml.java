package app.clonex.core;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

/**
 * Bộ đọc/ghi Android binary XML (AndroidManifest.xml đã biên dịch).
 * Mô hình hóa file thành danh sách node; chuỗi được giữ dạng String và chỉ
 * đánh chỉ số lại khi ghi, nên chèn/sửa thuộc tính không phải dịch chỉ số thủ công.
 */
public final class Axml {
    public static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";
    public static final int T_REF = 0x01, T_STRING = 0x03, T_INT_DEC = 0x10, T_BOOL = 0x12;

    private static final int CH_XML = 0x0003, CH_POOL = 0x0001, CH_RESMAP = 0x0180;
    private static final int CH_NS_START = 0x0100, CH_NS_END = 0x0101,
            CH_ELEM_START = 0x0102, CH_ELEM_END = 0x0103, CH_CDATA = 0x0104;

    public final List<Node> nodes = new ArrayList<>();
    /** Tên thuộc tính có resource id, theo đúng thứ tự trong resource map. */
    public final LinkedHashMap<String, Integer> idNames = new LinkedHashMap<>();

    public static abstract class Node { public int line; }

    public static final class NsStart extends Node { public String prefix, uri; }

    public static final class NsEnd extends Node { public String prefix, uri; }

    public static final class ElemEnd extends Node { public String ns, name; }

    public static final class Cdata extends Node { public String text; }

    public static final class Attr {
        public String ns, name, raw, str;
        public int resId, type, data;

        public Attr(String ns, String name, int resId) {
            this.ns = ns; this.name = name; this.resId = resId;
        }
        public Attr setString(String v) { type = T_STRING; str = v; raw = v; data = 0; return this; }
        public Attr setBool(boolean b) { type = T_BOOL; data = b ? -1 : 0; raw = b ? "true" : "false"; str = null; return this; }
        public Attr setInt(int v) { type = T_INT_DEC; data = v; raw = Integer.toString(v); str = null; return this; }
    }

    public static final class Elem extends Node {
        public String ns, name;
        public final List<Attr> attrs = new ArrayList<>();

        public Attr get(String attrNs, String attrName) {
            for (Attr a : attrs) if (Objects.equals(a.ns, attrNs) && a.name.equals(attrName)) return a;
            return null;
        }
        public Attr android(String attrName) { return get(ANDROID_NS, attrName); }

        public String androidStr(String attrName) {
            Attr a = android(attrName);
            return a != null && a.type == T_STRING ? a.str : null;
        }
        public void removeAndroid(String attrName) {
            attrs.removeIf(a -> ANDROID_NS.equals(a.ns) && a.name.equals(attrName));
        }
        /** Chèn thuộc tính giữ thứ tự tăng dần theo resource id (thuộc tính không có id nằm cuối). */
        public void add(Attr a) {
            int pos = attrs.size();
            for (int i = 0; i < attrs.size(); i++) {
                int id = attrs.get(i).resId;
                if (id == 0 || (a.resId != 0 && Integer.compareUnsigned(id, a.resId) > 0)) { pos = i; break; }
            }
            attrs.add(pos, a);
        }
    }

    // ------------------------------------------------------------------ parse

    public static Axml parse(byte[] b) {
        ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        if ((bb.getShort(0) & 0xffff) != CH_XML) throw new IllegalArgumentException("Không phải binary XML");
        int total = Math.min(bb.getInt(4), b.length);
        int pos = bb.getShort(2) & 0xffff;
        String[] pool = new String[0];
        int[] res = new int[0];
        Axml x = new Axml();
        while (pos + 8 <= total) {
            int type = bb.getShort(pos) & 0xffff;
            int size = bb.getInt(pos + 4);
            if (size < 8) throw new IllegalArgumentException("Chunk hỏng tại " + pos);
            switch (type) {
                case CH_POOL:
                    pool = readPool(bb, b, pos);
                    break;
                case CH_RESMAP: {
                    int n = (size - 8) / 4;
                    res = new int[n];
                    for (int i = 0; i < n; i++) res[i] = bb.getInt(pos + 8 + 4 * i);
                    for (int i = 0; i < n && i < pool.length; i++) x.idNames.putIfAbsent(pool[i], res[i]);
                    break;
                }
                case CH_NS_START: {
                    NsStart n = new NsStart();
                    n.line = bb.getInt(pos + 8);
                    n.prefix = str(pool, bb.getInt(pos + 16));
                    n.uri = str(pool, bb.getInt(pos + 20));
                    x.nodes.add(n);
                    break;
                }
                case CH_NS_END: {
                    NsEnd n = new NsEnd();
                    n.line = bb.getInt(pos + 8);
                    n.prefix = str(pool, bb.getInt(pos + 16));
                    n.uri = str(pool, bb.getInt(pos + 20));
                    x.nodes.add(n);
                    break;
                }
                case CH_ELEM_START: {
                    Elem e = new Elem();
                    e.line = bb.getInt(pos + 8);
                    e.ns = str(pool, bb.getInt(pos + 16));
                    e.name = str(pool, bb.getInt(pos + 20));
                    int attrStart = bb.getShort(pos + 24) & 0xffff;
                    int attrSize = bb.getShort(pos + 26) & 0xffff;
                    int attrCount = bb.getShort(pos + 28) & 0xffff;
                    for (int i = 0; i < attrCount; i++) {
                        int p = pos + 16 + attrStart + i * attrSize;
                        int nsIdx = bb.getInt(p), nameIdx = bb.getInt(p + 4), rawIdx = bb.getInt(p + 8);
                        int dtype = b[p + 15] & 0xff;
                        int data = bb.getInt(p + 16);
                        Attr a = new Attr(str(pool, nsIdx), str(pool, nameIdx),
                                nameIdx >= 0 && nameIdx < res.length ? res[nameIdx] : 0);
                        a.type = dtype;
                        a.raw = str(pool, rawIdx);
                        if (dtype == T_STRING) { a.str = str(pool, data); if (a.raw == null) a.raw = a.str; }
                        else a.data = data;
                        e.attrs.add(a);
                    }
                    x.nodes.add(e);
                    break;
                }
                case CH_ELEM_END: {
                    ElemEnd n = new ElemEnd();
                    n.line = bb.getInt(pos + 8);
                    n.ns = str(pool, bb.getInt(pos + 16));
                    n.name = str(pool, bb.getInt(pos + 20));
                    x.nodes.add(n);
                    break;
                }
                case CH_CDATA: {
                    Cdata n = new Cdata();
                    n.line = bb.getInt(pos + 8);
                    n.text = str(pool, bb.getInt(pos + 16));
                    x.nodes.add(n);
                    break;
                }
                default:
                    break; // chunk lạ: bỏ qua
            }
            pos += size;
        }
        return x;
    }

    private static String str(String[] pool, int idx) {
        return idx < 0 || idx >= pool.length ? null : pool[idx];
    }

    private static String[] readPool(ByteBuffer bb, byte[] b, int pos) {
        int hs = bb.getShort(pos + 2) & 0xffff;
        int count = bb.getInt(pos + 8);
        int styleCount = bb.getInt(pos + 12);
        int flags = bb.getInt(pos + 16);
        int strStart = bb.getInt(pos + 20);
        if (styleCount != 0) throw new IllegalArgumentException("String pool có style - không hỗ trợ");
        boolean utf8 = (flags & (1 << 8)) != 0;
        String[] out = new String[count];
        for (int i = 0; i < count; i++) {
            int p = pos + strStart + bb.getInt(pos + hs + 4 * i);
            if (utf8) {
                int n = b[p] & 0xff;
                if ((n & 0x80) != 0) { p += 2; } else p += 1;
                int m = b[p] & 0xff;
                if ((m & 0x80) != 0) { m = ((m & 0x7f) << 8) | (b[p + 1] & 0xff); p += 2; } else p += 1;
                out[i] = new String(b, p, m, StandardCharsets.UTF_8);
            } else {
                int n = bb.getShort(p) & 0xffff;
                p += 2;
                if ((n & 0x8000) != 0) { n = ((n & 0x7fff) << 16) | (bb.getShort(p) & 0xffff); p += 2; }
                out[i] = new String(b, p, n * 2, StandardCharsets.UTF_16LE);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ write

    private static final class Out extends ByteArrayOutputStream {
        void u8(int v) { write(v); }
        void u16(int v) { write(v); write(v >> 8); }
        void u32(int v) { write(v); write(v >> 8); write(v >> 16); write(v >> 24); }
        void put(byte[] a) { write(a, 0, a.length); }
        void align4() { while (size() % 4 != 0) write(0); }
    }

    public byte[] toBytes() {
        for (Node n : nodes) {
            if (!(n instanceof Elem)) continue;
            for (Attr a : ((Elem) n).attrs) {
                if (a.resId == 0) continue;
                Integer old = idNames.get(a.name);
                if (old == null) idNames.put(a.name, a.resId);
                else if (old != a.resId) throw new IllegalStateException("Xung đột id cho " + a.name);
            }
        }
        LinkedHashMap<String, Integer> pool = new LinkedHashMap<>();
        for (String s : idNames.keySet()) pool.put(s, pool.size());
        for (Node n : nodes) {
            if (n instanceof NsStart) { reg(pool, ((NsStart) n).prefix); reg(pool, ((NsStart) n).uri); }
            else if (n instanceof NsEnd) { reg(pool, ((NsEnd) n).prefix); reg(pool, ((NsEnd) n).uri); }
            else if (n instanceof Elem) {
                Elem e = (Elem) n;
                reg(pool, e.ns); reg(pool, e.name);
                for (Attr a : e.attrs) {
                    reg(pool, a.ns); reg(pool, a.name); reg(pool, a.raw);
                    if (a.type == T_STRING) reg(pool, a.str);
                }
            } else if (n instanceof ElemEnd) { reg(pool, ((ElemEnd) n).ns); reg(pool, ((ElemEnd) n).name); }
            else if (n instanceof Cdata) reg(pool, ((Cdata) n).text);
        }

        Out body = new Out();
        writePool(body, pool);
        if (!idNames.isEmpty()) {
            body.u16(CH_RESMAP); body.u16(8); body.u32(8 + 4 * idNames.size());
            for (int id : idNames.values()) body.u32(id);
        }
        for (Node n : nodes) {
            if (n instanceof NsStart || n instanceof NsEnd) {
                boolean start = n instanceof NsStart;
                String prefix = start ? ((NsStart) n).prefix : ((NsEnd) n).prefix;
                String uri = start ? ((NsStart) n).uri : ((NsEnd) n).uri;
                body.u16(start ? CH_NS_START : CH_NS_END); body.u16(16); body.u32(24);
                body.u32(n.line); body.u32(-1); body.u32(ix(pool, prefix)); body.u32(ix(pool, uri));
            } else if (n instanceof Elem) {
                Elem e = (Elem) n;
                body.u16(CH_ELEM_START); body.u16(16); body.u32(36 + 20 * e.attrs.size());
                body.u32(n.line); body.u32(-1); body.u32(ix(pool, e.ns)); body.u32(ix(pool, e.name));
                body.u16(20); body.u16(20); body.u16(e.attrs.size()); body.u16(0); body.u16(0); body.u16(0);
                for (Attr a : e.attrs) {
                    body.u32(ix(pool, a.ns)); body.u32(ix(pool, a.name));
                    body.u32(ix(pool, a.raw != null ? a.raw : (a.type == T_STRING ? a.str : null)));
                    body.u16(8); body.u8(0); body.u8(a.type);
                    body.u32(a.type == T_STRING ? ix(pool, a.str) : a.data);
                }
            } else if (n instanceof ElemEnd) {
                ElemEnd e = (ElemEnd) n;
                body.u16(CH_ELEM_END); body.u16(16); body.u32(24);
                body.u32(n.line); body.u32(-1); body.u32(ix(pool, e.ns)); body.u32(ix(pool, e.name));
            } else if (n instanceof Cdata) {
                Cdata c = (Cdata) n;
                body.u16(CH_CDATA); body.u16(16); body.u32(28);
                body.u32(n.line); body.u32(-1); body.u32(ix(pool, c.text));
                body.u16(8); body.u8(0); body.u8(T_STRING); body.u32(ix(pool, c.text));
            }
        }
        Out file = new Out();
        file.u16(CH_XML); file.u16(8); file.u32(8 + body.size());
        file.put(body.toByteArray());
        return file.toByteArray();
    }

    private static void reg(LinkedHashMap<String, Integer> pool, String s) {
        if (s != null && !pool.containsKey(s)) pool.put(s, pool.size());
    }

    private static int ix(LinkedHashMap<String, Integer> pool, String s) {
        return s == null ? -1 : pool.get(s);
    }

    private static void writePool(Out out, LinkedHashMap<String, Integer> pool) {
        Out strings = new Out();
        int[] offsets = new int[pool.size()];
        int i = 0;
        for (String s : pool.keySet()) {
            offsets[i++] = strings.size();
            int len = s.length();
            if (len > 0x7fff) { strings.u16((len >> 16) | 0x8000); strings.u16(len & 0xffff); }
            else strings.u16(len);
            strings.put(s.getBytes(StandardCharsets.UTF_16LE));
            strings.u16(0);
        }
        strings.align4();
        int count = pool.size();
        int stringsStart = 28 + 4 * count;
        out.u16(CH_POOL); out.u16(28); out.u32(stringsStart + strings.size());
        out.u32(count); out.u32(0); out.u32(0); out.u32(stringsStart); out.u32(0);
        for (int off : offsets) out.u32(off);
        out.put(strings.toByteArray());
    }

    /** Chỉ số node ElemEnd tương ứng với Elem tại start. */
    public int matchEnd(int start) {
        int depth = 0;
        for (int j = start; j < nodes.size(); j++) {
            Node n = nodes.get(j);
            if (n instanceof Elem) depth++;
            else if (n instanceof ElemEnd && --depth == 0) return j;
        }
        throw new IllegalStateException("Thiếu thẻ đóng");
    }

    public String dump() {
        StringBuilder sb = new StringBuilder();
        int depth = 0;
        for (Node n : nodes) {
            if (n instanceof ElemEnd) depth--;
            if (n instanceof Elem) {
                Elem e = (Elem) n;
                for (int i = 0; i < depth; i++) sb.append("  ");
                sb.append('<').append(e.name);
                for (Attr a : e.attrs) {
                    sb.append(' ').append(a.ns != null ? "android:" : "").append(a.name).append('=');
                    sb.append(a.type == T_STRING ? "\"" + a.str + "\"" : a.type == T_BOOL ? (a.data != 0 ? "true" : "false") : Integer.toString(a.data));
                }
                sb.append(">\n");
                depth++;
            }
        }
        return sb.toString();
    }
}
