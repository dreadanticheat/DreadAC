package com.dreadac.vpn;

import com.dreadac.DreadAC;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks a player's IP for VPN, proxy and hosting use.
 * Sources: proxycheck.io (primary) and ip-api.com (second source).
 */
public final class VpnService {

    public static final class Result {
        private final boolean proxy;
        private final String type;
        private final String country;
        private final String error;

        Result(boolean proxy, String type, String country, String error) {
            this.proxy = proxy;
            this.type = type;
            this.country = country;
            this.error = error;
        }

        public static Result error(String message) {
            return new Result(false, "Unknown", "Unknown", message);
        }

        public boolean isProxy() {
            return proxy;
        }

        public String getType() {
            return type;
        }

        public String getCountry() {
            return country;
        }

        public String getError() {
            return error;
        }

        public boolean isError() {
            return error != null;
        }
    }

    private static final class Cached {
        final Result result;
        final long time;

        Cached(Result result, long time) {
            this.result = result;
            this.time = time;
        }
    }

    private static final Pattern STATUS = Pattern.compile("\"status\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern PROXY = Pattern.compile("\"proxy\"\\s*:\\s*\"?([a-zA-Z]+)\"?");
    private static final Pattern TYPE = Pattern.compile("\"type\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern COUNTRY = Pattern.compile("\"country\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern MESSAGE = Pattern.compile("\"message\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern HOSTING = Pattern.compile("\"hosting\"\\s*:\\s*\"?([a-zA-Z]+)\"?");

    private final DreadAC plugin;
    private final Map<UUID, Cached> cache = new ConcurrentHashMap<>();

    public VpnService(DreadAC plugin) {
        this.plugin = plugin;
    }

    public Result getCached(UUID uuid) {
        Cached cached = cache.get(uuid);
        if (cached == null) {
            return null;
        }
        long maxAge = plugin.getConfig().getLong("vpn.cache-minutes", 60) * 60_000L;
        if (System.currentTimeMillis() - cached.time > maxAge) {
            cache.remove(uuid);
            return null;
        }
        return cached.result;
    }

    /**
     * Checks the player asynchronously. The callback and the optional VPN alert
     * run on the main server thread. Pass null for no callback.
     */
    public void checkAsync(Player player, Consumer<Result> callback) {
        if (!plugin.getConfig().getBoolean("vpn.enabled", true)) {
            Result result = Result.error("VPN checks are disabled in the config.");
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (callback != null && player.isOnline()) {
                    callback.accept(result);
                }
            });
            return;
        }

        UUID uuid = player.getUniqueId();
        Result cached = getCached(uuid);
        if (cached != null) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (callback != null && player.isOnline()) {
                    callback.accept(cached);
                }
            });
            return;
        }

        InetSocketAddress address = player.getAddress();
        if (address == null || address.getAddress() == null) {
            if (callback != null) {
                callback.accept(Result.error("No IP address available."));
            }
            return;
        }
        String ip = address.getAddress().getHostAddress();
        if (isLocal(address.getAddress())) {
            Result result = new Result(false, "Local network", "Local", null);
            cache.put(uuid, new Cached(result, System.currentTimeMillis()));
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (callback != null && player.isOnline()) {
                    callback.accept(result);
                }
            });
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Result result = query(ip);
            if (result.isError()) {
                plugin.getLogger().warning("VPN lookup for " + ip + " failed: " + result.getError());
            } else {
                cache.put(uuid, new Cached(result, System.currentTimeMillis()));
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (callback != null && player.isOnline()) {
                    callback.accept(result);
                }
                if (result.isProxy() && !result.isError() && player.isOnline()
                        && plugin.getConfig().getBoolean("vpn.alert", true)) {
                    String detail = result.getType() + ", " + result.getCountry();
                    String type = result.getType() == null ? "" : result.getType().toLowerCase(Locale.ROOT);
                    boolean vpnType = type.contains("vpn") || type.contains("tor")
                            || (!type.contains("proxy") && !type.contains("hosting")
                            && !type.contains("socks") && !type.contains("compromised"));
                    com.dreadac.checks.CheckTrigger.hit(plugin, player,
                            vpnType ? "vpn" : "proxy", detail);
                }
            });
        });
    }

    public void clearCache() {
        cache.clear();
    }

    /** Local and private IP addresses can not be looked up. */
    private static boolean isLocal(InetAddress address) {
        return address.isLoopbackAddress() || address.isSiteLocalAddress()
                || address.isLinkLocalAddress() || address.isAnyLocalAddress();
    }

    /** Asks both sources and combines the answers. */
    private Result query(String ip) {
        Result primary = queryProxycheck(ip);
        Result second = null;
        if (plugin.getConfig().getBoolean("vpn.use-second-source", true)) {
            second = queryIpApi(ip);
        }

        boolean primaryOk = primary != null && !primary.isError();
        boolean secondOk = second != null && !second.isError();

        if (!primaryOk && !secondOk) {
            String reason = primary != null && primary.isError()
                    ? primary.getError()
                    : (second != null && second.isError() ? second.getError() : "Lookup failed");
            return Result.error(reason);
        }

        boolean proxy = (primaryOk && primary.isProxy()) || (secondOk && second.isProxy());
        String type;
        if (primaryOk && primary.isProxy()) {
            type = primary.getType();
        } else if (secondOk && second.isProxy()) {
            type = second.getType();
        } else if (primaryOk) {
            type = primary.getType();
        } else {
            type = second.getType();
        }

        String country = primaryOk ? primary.getCountry() : second.getCountry();
        if (country == null || country.equals("Unknown")) {
            country = secondOk ? second.getCountry() : "Unknown";
        }
        return new Result(proxy, type == null ? "Unknown" : type, country == null ? "Unknown" : country, null);
    }

    private Result queryProxycheck(String ip) {
        try {
            String key = plugin.getConfig().getString("vpn.api-key", "");
            String urlTemplate = plugin.getConfig().getString("vpn.api-url",
                    "https://proxycheck.io/v2/%ip%?key=%key%&vpn=1&asn=1");
            String url = urlTemplate
                    .replace("%ip%", URLEncoder.encode(ip, "UTF-8"))
                    .replace("%key%", key == null ? "" : URLEncoder.encode(key, "UTF-8"))
                    .replace("key=&", "");

            Response response = get(url);
            if (response == null) {
                return Result.error("proxycheck.io: no response");
            }
            String json = response.body;
            String message = find(MESSAGE, json);
            if (response.code != 200) {
                return Result.error("proxycheck.io: HTTP " + response.code
                        + (message == null ? "" : ", " + message));
            }

            String status = find(STATUS, json);
            String proxyValue = find(PROXY, json);
            boolean hasData = proxyValue != null;
            if (status != null && !status.equalsIgnoreCase("ok") && !hasData) {
                return Result.error("proxycheck.io: " + (message != null ? message : status));
            }

            boolean proxy = isYes(proxyValue);
            String type = find(TYPE, json);
            String country = find(COUNTRY, json);
            if (!proxy && type != null && isProxyType(type)) {
                proxy = true;
            }
            if (!proxy && type != null && type.equalsIgnoreCase("Hosting")
                    && plugin.getConfig().getBoolean("vpn.flag-hosting", true)) {
                proxy = true;
            }
            return new Result(proxy, type == null ? "Unknown" : type, country == null ? "Unknown" : country, null);
        } catch (Exception e) {
            return Result.error("proxycheck.io: " + describe(e));
        }
    }

    private Result queryIpApi(String ip) {
        try {
            String url = "http://ip-api.com/json/" + URLEncoder.encode(ip, "UTF-8")
                    + "?fields=status,message,country,proxy,hosting";
            Response response = get(url);
            if (response == null) {
                return Result.error("ip-api.com: no response");
            }
            String json = response.body;
            String message = find(MESSAGE, json);
            if (response.code != 200) {
                return Result.error("ip-api.com: HTTP " + response.code
                        + (message == null ? "" : ", " + message));
            }
            String status = find(STATUS, json);
            if (status != null && !status.equalsIgnoreCase("success")) {
                return Result.error("ip-api.com: " + (message != null ? message : status));
            }

            boolean proxy = isYes(find(PROXY, json));
            boolean hosting = isYes(find(HOSTING, json))
                    && plugin.getConfig().getBoolean("vpn.flag-hosting", true);
            String country = find(COUNTRY, json);
            String type = proxy ? "Proxy" : (hosting ? "Hosting" : "Residential");
            return new Result(proxy || hosting, type, country == null ? "Unknown" : country, null);
        } catch (Exception e) {
            return Result.error("ip-api.com: " + describe(e));
        }
    }

    private static final class Response {
        final int code;
        final String body;

        Response(int code, String body) {
            this.code = code;
            this.body = body;
        }
    }

    private Response get(String url) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(3000);
            connection.setReadTimeout(4000);
            connection.setRequestProperty("User-Agent", "DreadAC/" + plugin.getDescription().getVersion());

            int code = connection.getResponseCode();
            InputStream stream = code == 200 ? connection.getInputStream() : connection.getErrorStream();
            String body = "";
            if (stream != null) {
                StringBuilder builder = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        builder.append(line).append('\n');
                    }
                }
                body = builder.toString();
            }
            return new Response(code, body);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static boolean isYes(String value) {
        return value != null && (value.equalsIgnoreCase("yes") || value.equalsIgnoreCase("true"));
    }

    private static boolean isProxyType(String type) {
        String lower = type.toLowerCase(Locale.ROOT);
        return lower.contains("vpn") || lower.contains("tor") || lower.contains("socks")
                || lower.contains("proxy") || lower.contains("compromised");
    }

    private static String describe(Exception e) {
        return e.getClass().getSimpleName() + (e.getMessage() == null ? "" : " (" + e.getMessage() + ")");
    }

    private static String find(Pattern pattern, String input) {
        Matcher matcher = pattern.matcher(input);
        return matcher.find() ? matcher.group(1) : null;
    }
}
