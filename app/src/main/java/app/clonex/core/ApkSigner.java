package app.clonex.core;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;

/**
 * Ký APK theo APK Signature Scheme v2 (đủ cho Android 7.0+; Android 11+ bắt buộc v2 trở lên
 * khi targetSdk>=30). Đầu vào phải là zip chưa có signing block (đầu ra của ApkRewriter).
 */
public final class ApkSigner {
    private static final int CHUNK = 1 << 20;
    private static final int ALGO_RSA_SHA256 = 0x0103;
    private static final int V2_ID = 0x7109871a;
    private static final byte[] MAGIC = "APK Sig Block 42".getBytes();

    private ApkSigner() {}

    public static void sign(File in, File out, PrivateKey key, X509Certificate cert) throws Exception {
        try (RandomAccessFile raf = new RandomAccessFile(in, "r")) {
            long eocd = Zip.findEocd(raf);
            byte[] tail = new byte[(int) (raf.length() - eocd)];
            raf.seek(eocd);
            raf.readFully(tail);
            long cdOff = le32(tail, 16);

            byte[] digest = topDigest(raf, cdOff, cdOff, eocd, tail);

            byte[] digestRec = cat(le(ALGO_RSA_SHA256), lp(digest));
            byte[] signedData = cat(lp(lp(digestRec)), lp(lp(lp(cert.getEncoded()))), le(0));
            Signature sg = Signature.getInstance("SHA256withRSA");
            sg.initSign(key);
            sg.update(signedData);
            byte[] sig = sg.sign();
            byte[] sigRec = cat(le(ALGO_RSA_SHA256), lp(sig));
            byte[] signer = cat(lp(signedData), lp(lp(sigRec)), lp(cert.getPublicKey().getEncoded()));
            byte[] signers = lp(lp(signer));

            ByteArrayOutputStream pair = new ByteArrayOutputStream();
            pair.write(le64(4 + signers.length));
            pair.write(le(V2_ID));
            pair.write(signers);
            byte[] pairs = pair.toByteArray();
            long blockSize = pairs.length + 8 + 16;

            ByteArrayOutputStream block = new ByteArrayOutputStream();
            block.write(le64(blockSize));
            block.write(pairs);
            block.write(le64(blockSize));
            block.write(MAGIC);
            byte[] blockBytes = block.toByteArray();

            // EOCD mới: offset central directory dịch đi đúng bằng kích thước signing block
            byte[] newTail = tail.clone();
            System.arraycopy(le(cdOff + blockBytes.length), 0, newTail, 16, 4);

            try (OutputStream os = new BufferedOutputStream(new FileOutputStream(out), 1 << 16)) {
                copy(raf, 0, cdOff, os);
                os.write(blockBytes);
                copy(raf, cdOff, eocd, os);
                os.write(newTail);
            }
        }
    }

    /** Kiểm tra chữ ký v2 tự sinh: tính lại digest và xác minh chữ ký. */
    public static boolean verify(File apk) throws Exception {
        try (RandomAccessFile raf = new RandomAccessFile(apk, "r")) {
            long eocd = Zip.findEocd(raf);
            byte[] tail = new byte[(int) (raf.length() - eocd)];
            raf.seek(eocd);
            raf.readFully(tail);
            long cdOff = le32(tail, 16);
            byte[] magic = new byte[16];
            raf.seek(cdOff - 16);
            raf.readFully(magic);
            if (!java.util.Arrays.equals(magic, MAGIC)) return false;
            byte[] sz = new byte[8];
            raf.seek(cdOff - 24);
            raf.readFully(sz);
            long size = ByteBuffer.wrap(sz).order(ByteOrder.LITTLE_ENDIAN).getLong();
            long blockStart = cdOff - size - 8;
            byte[] pairs = new byte[(int) (size - 24)];
            raf.seek(blockStart + 8);
            raf.readFully(pairs);
            ByteBuffer pb = ByteBuffer.wrap(pairs).order(ByteOrder.LITTLE_ENDIAN);
            while (pb.remaining() >= 12) {
                long len = pb.getLong();
                int id = pb.getInt();
                byte[] val = new byte[(int) len - 4];
                pb.get(val);
                if (id != V2_ID) continue;
                ByteBuffer v = ByteBuffer.wrap(val).order(ByteOrder.LITTLE_ENDIAN);
                v.getInt(); v.getInt(); // signers len, signer len
                int sdLen = v.getInt();
                byte[] signedData = new byte[sdLen];
                v.get(signedData);
                v.getInt(); v.getInt(); // signatures seq len, sig rec len
                v.getInt(); // algo
                byte[] sig = new byte[v.getInt()];
                v.get(sig);
                byte[] pub = new byte[v.getInt()];
                v.get(pub);
                ByteBuffer sd = ByteBuffer.wrap(signedData).order(ByteOrder.LITTLE_ENDIAN);
                sd.getInt(); sd.getInt(); sd.getInt(); // digests len, rec len, algo
                byte[] stored = new byte[sd.getInt()];
                sd.get(stored);
                byte[] now = topDigest(raf, blockStart, cdOff, eocd, tail);
                if (!java.util.Arrays.equals(stored, now)) return false;
                PublicKey pk = java.security.KeyFactory.getInstance("RSA")
                        .generatePublic(new java.security.spec.X509EncodedKeySpec(pub));
                Signature sg = Signature.getInstance("SHA256withRSA");
                sg.initVerify(pk);
                sg.update(signedData);
                return sg.verify(sig);
            }
            return false;
        }
    }

    /** section1 = [0, s1End), section2 = [cdOff, eocd), section3 = EOCD với offset CD = s1End. */
    private static byte[] topDigest(RandomAccessFile raf, long s1End, long cdOff, long eocd, byte[] tail) throws Exception {
        List<byte[]> d = new ArrayList<>();
        digestRange(raf, 0, s1End, d);
        digestRange(raf, cdOff, eocd, d);
        byte[] t = tail.clone();
        System.arraycopy(le(s1End), 0, t, 16, 4);
        d.add(chunk(t, t.length));
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update((byte) 0x5a);
        md.update(le(d.size()));
        for (byte[] x : d) md.update(x);
        return md.digest();
    }

    private static void digestRange(RandomAccessFile raf, long start, long end, List<byte[]> out) throws Exception {
        byte[] buf = new byte[CHUNK];
        for (long p = start; p < end; p += CHUNK) {
            int n = (int) Math.min(CHUNK, end - p);
            raf.seek(p);
            raf.readFully(buf, 0, n);
            out.add(chunk(buf, n));
        }
    }

    private static byte[] chunk(byte[] b, int n) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update((byte) 0xa5);
        md.update(le(n));
        md.update(b, 0, n);
        return md.digest();
    }

    private static void copy(RandomAccessFile raf, long from, long to, OutputStream os) throws IOException {
        byte[] buf = new byte[1 << 16];
        raf.seek(from);
        long left = to - from;
        while (left > 0) {
            int n = raf.read(buf, 0, (int) Math.min(buf.length, left));
            if (n < 0) throw new IOException("EOF");
            os.write(buf, 0, n);
            left -= n;
        }
    }

    private static long le32(byte[] b, int o) {
        return (b[o] & 0xffL) | (b[o + 1] & 0xffL) << 8 | (b[o + 2] & 0xffL) << 16 | (b[o + 3] & 0xffL) << 24;
    }
    private static byte[] le(long v) {
        return new byte[]{(byte) v, (byte) (v >> 8), (byte) (v >> 16), (byte) (v >> 24)};
    }
    private static byte[] le64(long v) {
        return ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(v).array();
    }
    private static byte[] lp(byte[] b) { return cat(le(b.length), b); }
    private static byte[] cat(byte[]... parts) {
        int n = 0;
        for (byte[] p : parts) n += p.length;
        byte[] r = new byte[n];
        int o = 0;
        for (byte[] p : parts) { System.arraycopy(p, 0, r, o, p.length); o += p.length; }
        return r;
    }
}
