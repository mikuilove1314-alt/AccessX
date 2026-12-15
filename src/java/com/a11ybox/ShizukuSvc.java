package com.a11ybox;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

public class ShizukuSvc extends IUserSvc.Stub {

    @Override
    public String run(String cmd) {
        StringBuilder sb = new StringBuilder();
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"/system/bin/sh", "-c", cmd});
            byte[] out = readAll(p.getInputStream());
            byte[] err = readAll(p.getErrorStream());
            boolean fin = p.waitFor(20, TimeUnit.SECONDS);
            if (!fin) {
                p.destroy();
                sb.append("(userservice 超时 20s)\n");
            }
            sb.append(new String(out, "UTF-8"));
            sb.append(new String(err, "UTF-8"));
            sb.append("\n[exit=").append(fin ? p.exitValue() : -1).append("]\n");
        } catch (Throwable t) {
            sb.append("userservice 执行失败: ").append(t).append("\n");
        }
        return sb.toString();
    }

    @Override
    public int uid() {
        return android.os.Process.myUid();
    }

    private static byte[] readAll(InputStream in) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
                if (bos.size() > 400000) break;
            }
            in.close();
            return bos.toByteArray();
        } catch (Throwable t) {
            return new byte[0];
        }
    }
}
