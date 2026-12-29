package com.safwat.hr.controller._public.system;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

/**
 * أدوات مشتركة: اكتشاف نظام التشغيل، والمسارات، وصلاحيات التنفيذ.
 */
final class OsSupport {

    static final boolean WINDOWS = System.getProperty("os.name", "")
            .toLowerCase(Locale.ROOT).contains("win");
    static final boolean LINUX = System.getProperty("os.name", "")
            .toLowerCase(Locale.ROOT).contains("linux");

    private OsSupport() {
    }

    /**
     * يضيف .exe على ويندوز بس.
     */
    static String exe(String base) {
        return WINDOWS ? base + ".exe" : base;
    }

    /**
     * PostgreSQL مابيشتغلش بصلاحيات root على لينكس.
     */
    static boolean isRootUser() {
        return LINUX && "root".equals(System.getProperty("user.name"));
    }

    static Path appDir() {
        return Paths.get(System.getProperty("user.dir"));
    }

    static Path logsDir() {
        return appDir().resolve("logs");
    }

    /**
     * يدي صلاحية التنفيذ لملفات محددة بس (على لينكس).
     * بيتعمل نداء عليها للملفات التنفيذية بس (launcher و binaries بتاعة PostgreSQL)،
     * مش لكل الفولدر، عشان ملفات الإعدادات ما تبقاش executable.
     */
    static void makeExecutable(Path... files) {
        if (WINDOWS || files == null) return;
        for (Path p : files) {
            if (p != null && Files.isRegularFile(p)) {
                p.toFile().setExecutable(true, false);
            }
        }
    }
}