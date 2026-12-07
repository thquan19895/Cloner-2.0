package app.clonex.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

/**
 * Đọc/ghi zip tối giản cho APK: sao chép nguyên byte đã nén (không nén lại nên nhanh, ít RAM)
 * và căn lề (zipalign) cho entry STORED: 4 byte, riêng *.so là 16 KB.
 */
public final class Zip {
    public static final int STORED = 0, DEFLATED = 8;
    private static final int DOS_TIME = 0, DOS_DATE = ((2009 - 1980) << 9) | (1 << 5) | 1;

    private Zip() {}

    public static final class Entry {
        public String name;
        public int flags, method;
        public long crc, csize, usize, lho;
    }

    public static long findEocd(RandomAccessFile raf) throws IOException {
        long len = raf.length();
        int n = (int) Math.min(len, 22 + 65535);
        byte[] buf = new byte[n];
        raf.seek(len - n);
        raf.readFully(buf);
        for (int i = n - 22; i >= 0; i--) {
            if (buf[i] == 0x50 && buf[i + 1] == 0x4b && buf[i + 2] == 0x05 && buf[i + 3] == 0x06) return len - n + i;
        }
        throw new IOException("Không tìm thấy EOCD - không phải zip/APK");
    }

    // ------------------------------------------------------------------- đọc

    public static final class In implements Closeable {
        final RandomAccessFile raf;
        public final List<Entry> entries = new ArrayList<>();
        private final Map<String, Entry> byName = new HashMap<>();

        public In(File f) throws IOException {
            raf = new RandomAccessFile(f, "r");
            long eocd = findEocd(raf);
            byte[] e = new byte[22];
            raf.seek(eocd);
            raf.readFully(e);
            ByteBuffer eb = ByteBuffer.wrap(e).order(ByteOrder.LITTLE_ENDIAN);
            int count = eb.getShort(10) & 0xffff;
            long cdSize = eb.getInt(12) & 0xffffffffL, cdOff = eb.getInt(16) & 0xffffffffL;
            if (count == 0xffff || cdOff == 0xffffffffL) throw new IOException("ZIP64 chưa được hỗ trợ");
            byte[] cd = new byte[(int) cdSize];
            raf.seek(cdOff);
            raf.readFully(cd);
            ByteBuffer b = ByteBuffer.wrap(cd).order(ByteOrder.LITTLE_ENDIAN);
            int p = 0;
            for (int i = 0; i < count; i++) {
                if (b.getInt(p) != 0x02014b50) throw new IOException("Central directory hỏng");
                Entry en = new Entry();
                en.flags = b.getShort(p + 8) & 0xffff;
                en.method = b.getShort(p + 10) & 0xffff;
                en.crc = b.getInt(p + 16) & 0xffffffffL;
                en.csize = b.getInt(p + 20) & 0xffffffffL;
                en.usize = b.getInt(p + 24) & 0xffffffffL;
                int nl = b.getShort(p + 28) & 0xffff, xl = b.getShort(p + 30) & 0xffff, cl = b.getShort(p + 32) & 0xffff;
                en.lho = b.getInt(p + 42) & 0xffffffffL;
                en.name = new String(cd, p + 46, nl, StandardCharsets.UTF_8);
                entries.add(en);
                byName.put(en.name, en);
                p += 46 + nl + xl + cl;
            }
        }

        public Entry get(String name) { return byName.get(name); }

        private long dataOffset(Entry e) throws IOException {
            byte[] h = new byte[30];
            raf.seek(e.lho);
            raf.readFully(h);
            ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
            if (b.getInt(0) != 0x04034b50) throw new IOException("Local header hỏng: " + e.name);
            return e.lho + 30 + (b.getShort(26) & 0xffff) + (b.getShort(28) & 0xffff);
        }

        void copyRaw(Entry e, Out out) throws IOException {
            raf.seek(dataOffset(e));
            byte[] buf = new byte[1 << 16];
            long left = e.csize;
            while (left > 0) {
                int n = raf.read(buf, 0, (int) Math.min(buf.length, left));
                if (n < 0) throw new IOException("Cụt dữ liệu: " + e.name);
                out.write(buf, 0, n);
                left -= n;
            }
        }

        public byte[] read(String name) throws IOException {
            Entry e = byName.get(name);
            if (e == null) return null;
            byte[] raw = new byte[(int) e.csize];
            raf.seek(dataOffset(e));
            raf.readFully(raw);
            if (e.method == STORED) return raw;
            byte[] withDummy = new byte[raw.length + 1];
            System.arraycopy(raw, 0, withDummy, 0, raw.length);
            ByteArrayOutputStream bo = new ByteArrayOutputStream((int) e.usize);
            try (InputStream is = new InflaterInputStream(new ByteArrayInputStream(withDummy), new Inflater(true))) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            }
            return bo.toByteArray();
        }

        @Override public void close() throws IOException { raf.close(); }
    }

    // ------------------------------------------------------------------- ghi

    private static final class Rec {
        byte[] name; int flags, method; long crc, csize, usize, offset;
    }

    public static final class Out implements Closeable {
        private final OutputStream os;
        private long pos;
        private final List<Rec> recs = new ArrayList<>();

        public Out(OutputStream os) { this.os = os; }

        void write(byte[] b, int off, int len) throws IOException { os.write(b, off, len); pos += len; }

        private void u16(ByteArrayOutputStream o, int v) { o.write(v); o.write(v >> 8); }
        private void u32(ByteArrayOutputStream o, long v) { o.write((int) v); o.write((int) (v >> 8)); o.write((int) (v >> 16)); o.write((int) (v >> 24)); }

        private void begin(String name, int method, long crc, long csize, long usize) throws IOException {
            Rec r = new Rec();
            r.name = name.getBytes(StandardCharsets.UTF_8);
            boolean ascii = r.name.length == name.length();
            r.flags = ascii ? 0 : 0x0800;
            r.method = method; r.crc = crc; r.csize = csize; r.usize = usize;
            int align = method == STORED ? (name.endsWith(".so") ? 16384 : 4) : 0;
            int extra = 0;
            if (align > 0) {
                long dataStart = pos + 30 + r.name.length;
                int pad = (int) ((align - dataStart % align) % align);
                if (pad > 0 && pad < 4) pad += align;
                extra = pad;
            }
            r.offset = pos;
            ByteArrayOutputStream h = new ByteArrayOutputStream(30 + r.name.length + extra);
            u32(h, 0x04034b50); u16(h, 20); u16(h, r.flags); u16(h, method); u16(h, DOS_TIME); u16(h, DOS_DATE);
            u32(h, crc); u32(h, csize); u32(h, usize); u16(h, r.name.length); u16(h, extra);
            h.write(r.name, 0, r.name.length);
            if (extra > 0) { u16(h, 0xD935); u16(h, extra - 4); for (int i = 0; i < extra - 4; i++) h.write(0); }
            byte[] hb = h.toByteArray();
            write(hb, 0, hb.length);
            recs.add(r);
        }

        /** Sao chép nguyên entry (giữ phương thức nén) từ file nguồn. */
        public void addRaw(Entry e, In src) throws IOException {
            begin(e.name, e.method, e.crc, e.csize, e.usize);
            src.copyRaw(e, this);
        }

        public void addBytes(String name, byte[] data, boolean deflate) throws IOException {
            CRC32 crc = new CRC32();
            crc.update(data);
            byte[] body = data;
            int method = STORED;
            if (deflate) {
                Deflater d = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
                d.setInput(data);
                d.finish();
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                while (!d.finished()) bo.write(buf, 0, d.deflate(buf));
                d.end();
                if (bo.size() < data.length) { body = bo.toByteArray(); method = DEFLATED; }
            }
            begin(name, method, crc.getValue(), body.length, data.length);
            write(body, 0, body.length);
        }

        public void finish() throws IOException {
            long cdStart = pos;
            ByteArrayOutputStream cd = new ByteArrayOutputStream();
            for (Rec r : recs) {
                u32(cd, 0x02014b50); u16(cd, 20); u16(cd, 20); u16(cd, r.flags); u16(cd, r.method);
                u16(cd, DOS_TIME); u16(cd, DOS_DATE); u32(cd, r.crc); u32(cd, r.csize); u32(cd, r.usize);
                u16(cd, r.name.length); u16(cd, 0); u16(cd, 0); u16(cd, 0); u16(cd, 0); u32(cd, 0); u32(cd, r.offset);
                cd.write(r.name, 0, r.name.length);
            }
            u32(cd, 0x06054b50); u16(cd, 0); u16(cd, 0); u16(cd, recs.size()); u16(cd, recs.size());
            byte[] all = cd.toByteArray();
            int cdBytes = all.length - 12; // 12 byte đầu của EOCD đã nằm cuối buffer (sig 4 + 4*u16)
            write(all, 0, cdBytes);
            ByteArrayOutputStream tail = new ByteArrayOutputStream();
            // phần còn lại của EOCD
            tail.write(all, cdBytes, 12);
            u32(tail, cdBytes);
            u32(tail, cdStart);
            u16(tail, 0);
            byte[] t = tail.toByteArray();
            write(t, 0, t.length);
            os.flush();
        }

        @Override public void close() throws IOException { os.close(); }
    }
}
