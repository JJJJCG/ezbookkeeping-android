package io.github.jjjjcg.ezbookkeeping;

import java.net.URI;
import java.util.Locale;

/** Pure routing policy. The two origins never exchange credentials. */
final class Routes {
    private Routes() {}

    static String address(String input) {
        String v = input.trim();
        if (v.isEmpty()) throw new IllegalArgumentException("请填写服务器地址");
        if (!v.contains("://")) v = "https://" + v;
        URI uri;
        try { uri = URI.create(v); }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("地址格式不正确"); }
        if (!web(uri) || uri.getPort() == 0 || uri.getPort() > 65535
                || uri.getRawAuthority().endsWith(":") || uri.getRawQuery() != null) {
            throw new IllegalArgumentException("请填写 http(s) 站点地址，不含账号、密码或查询参数");
        }
        String path = uri.getRawPath();
        if (path.endsWith("/mobile") || path.endsWith("/desktop") || path.endsWith("/index.html"))
            path = path.substring(0, path.lastIndexOf('/') + 1);
        if (!path.endsWith("/")) path += "/";
        return URI.create(uri.getScheme().toLowerCase(Locale.ROOT) + "://" + uri.getRawAuthority()
                + path).normalize().toASCIIString();
    }

    private static boolean web(URI uri) {
        return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                && uri.getHost() != null && uri.getRawUserInfo() == null;
    }

    private static int port(URI u) {
        return u.getPort() >= 0 ? u.getPort() : ("https".equalsIgnoreCase(u.getScheme()) ? 443 : 80);
    }

    static boolean sameOrigin(String root, String link) {
        if (root == null || link == null) return false;
        try {
            URI a = URI.create(root), b = URI.create(link);
            return web(a) && web(b) && a.getHost().equalsIgnoreCase(b.getHost())
                    && a.getScheme().equalsIgnoreCase(b.getScheme()) && port(a) == port(b);
        } catch (IllegalArgumentException e) { return false; }
    }

    static String ssid(String raw) {
        if (raw == null || raw.isEmpty() || raw.equalsIgnoreCase("<unknown ssid>")) return "";
        if (raw.length() >= 2 && raw.startsWith("\"") && raw.endsWith("\""))
            return raw.substring(1, raw.length() - 1);
        return raw;
    }

    static boolean useLocal(boolean enabled, String local, String saved, String current) {
        return enabled && !local.isEmpty() && !saved.isEmpty() && saved.equals(current)
                && !saved.equalsIgnoreCase("<unknown ssid>");
    }

    // Never replace a subpage (particularly an editor) just because Wi-Fi changed.
    static boolean home(String root, String url) {
        if (!sameOrigin(root, url)) return false;
        URI u = URI.create(url);
        String path = u.getRawPath(), base = URI.create(root).getRawPath();
        String hash = u.getRawFragment();
        return (path.equals(base) || path.equals(base + "mobile") || path.equals(base + "desktop"))
                && u.getRawQuery() == null
                && (hash == null || hash.isEmpty() || hash.equals("/") || hash.equals("!/"));
    }
}
