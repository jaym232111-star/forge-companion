package dev.forgecompanion;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

final class Market
{
    final JsonArray names;
    final JsonObject latest, hour, pulse;
    final long fetched;

    Market(JsonArray names, JsonObject latest, JsonObject hour, JsonObject pulse, long fetched)
    {
        this.names = names;
        this.latest = latest;
        this.hour = hour;
        this.pulse = pulse;
        this.fetched = fetched;
    }

    private static JsonElement read(OkHttpClient client, String path) throws IOException
    {
        Request request = new Request.Builder().url("https://prices.runescape.wiki/api/v1/osrs/" + path)
            .header("User-Agent", "ForgeCompanion/0.2 (github.com/jaym232111-star/forge-companion)").build();
        try (Response response = client.newCall(request).execute())
        {
            if (!response.isSuccessful() || response.body() == null) throw new IOException("Wiki unavailable");
            return new JsonParser().parse(response.body().charStream());
        }
    }

    static Market fetch(OkHttpClient client, JsonArray cached) throws IOException
    {
        JsonArray mapping = cached == null ? read(client, "mapping").getAsJsonArray() : cached;
        JsonObject hour = read(client, "1h").getAsJsonObject();
        JsonObject pulse = read(client, "5m").getAsJsonObject();
        JsonObject latest = read(client, "latest").getAsJsonObject().getAsJsonObject("data");
        if (mapping.size() == 0 || latest == null || hour.getAsJsonObject("data") == null
            || pulse.getAsJsonObject("data") == null) throw new IOException("Incomplete response");
        return new Market(mapping, latest, hour, pulse, System.currentTimeMillis() / 1000);
    }

    static long num(JsonObject row, String key)
    {
        JsonElement value = row == null ? null : row.get(key);
        if (value == null || !value.isJsonPrimitive()) return 0;
        try
        {
            long n = value.getAsLong();
            return n > 0 && n <= Integer.MAX_VALUE ? n : 0;
        }
        catch (NumberFormatException ignored) { return 0; }
    }

    static long tax(long value) { return Math.min(5000000L, value / 50); }
    static boolean fresh(long now, long time, int age) { return time > 0 && time <= now + 60 && now - time <= age; }
    boolean ready(long now)
    {
        return fresh(now, fetched, 600) && fresh(now, num(hour, "timestamp"), 10800)
            && fresh(now, num(pulse, "timestamp"), 900);
    }

    long price(int id, boolean high, long now)
    {
        JsonObject row = latest.getAsJsonObject(Integer.toString(id));
        String side = high ? "high" : "low";
        return fresh(now, num(row, side + "Time"), 21600) ? num(row, side) : 0;
    }

    static final class Lot
    {
        String name;
        int id, limit, remaining;
        long buy, sell, net, down, gap, qty, low, high;
        final List<String> flags = new ArrayList<>();
        int rank() { return gap > 0 ? 2 : flags.isEmpty() ? 0 : 1; }
    }

    List<Lot> scan(long now, long budget, long floor, int cap, long goal, int units,
                   String search, ForgeData data, java.util.Map<Integer, Integer> used)
    {
        List<Lot> result = new ArrayList<>();
        if (!ready(now)) return result;
        for (JsonElement element : names)
        {
            JsonObject item = element.getAsJsonObject();
            int limit = (int)num(item, "limit");
            if (limit < 1 || limit > cap || !item.has("name")) continue;
            String name = item.get("name").getAsString();
            if (!name.toLowerCase(Locale.ROOT).contains(search.toLowerCase(Locale.ROOT))
                || data.offers.stream().anyMatch(o -> o.item.equals(name)
                    && ("BUYING".equals(o.state) || "SELLING".equals(o.state)))) continue;
            int id = (int)num(item, "id");
            String key = Integer.toString(id);
            int remaining = limit - used.getOrDefault(id, 0);
            if (remaining <= 0) continue;
            JsonObject x = latest.getAsJsonObject(key);
            JsonObject h = hour.getAsJsonObject("data").getAsJsonObject(key);
            JsonObject f = pulse.getAsJsonObject("data").getAsJsonObject(key);
            long low = num(x, "low"), high = num(x, "high");
            long hl = num(h, "avgLowPrice"), hh = num(h, "avgHighPrice");
            long lv = num(h, "lowPriceVolume"), hv = num(h, "highPriceVolume");
            long flow = Math.min(lv, hv);
            if (low < floor || high <= low || high > low * 1.25 || hl == 0 || hh == 0 || flow == 0
                || Math.abs(low / (double)hl - 1) > .15 || Math.abs(high / (double)hh - 1) > .15
                || !fresh(now, num(x, "highTime"), 3600) || !fresh(now, num(x, "lowTime"), 3600)) continue;
            long fl = num(f, "lowPriceVolume") > 0 ? num(f, "avgLowPrice") : 0;
            long fh = num(f, "highPriceVolume") > 0 ? num(f, "avgHighPrice") : 0;
            long entry = Math.max(low, Math.max(hl, fl)) + 1;
            long sell = Math.min(high, Math.min(hh, fh > 0 ? fh : high)) - 1;
            long buy = Math.min(entry, sell - tax(sell) - goal);
            if (buy < 1 || sell <= entry || buy > budget) continue;
            Lot t = new Lot();
            t.id = id;
            t.name = name;
            t.limit = limit;
            t.remaining = remaining;
            t.low = lv;
            t.high = hv;
            t.buy = buy;
            t.sell = sell;
            t.gap = entry - buy;
            t.net = sell - tax(sell) - buy;
            long stress = sell * 99 / 100;
            t.down = stress - tax(stress) - buy;
            t.qty = Math.min(Math.min(units, remaining), Math.min(budget / buy, Math.max(1, flow / 10)));
            if (now - num(hour, "timestamp") > 9000) t.flags.add("Delayed hour");
            if (now - Math.min(num(x, "highTime"), num(x, "lowTime")) > 900) t.flags.add("Quote over 15m");
            if (flow < 10) t.flags.add("Thin hour");
            if (fl == 0 || fh == 0) t.flags.add("Missing 5m side");
            if (Math.max(lv, hv) > flow * 10) t.flags.add("Uneven flow");
            if (t.down <= 0) t.flags.add("1% drop erases profit");
            result.add(t);
        }
        result.sort(Comparator.comparingInt(Lot::rank).thenComparingLong(t -> t.gap)
            .thenComparingLong(t -> -t.down * t.qty));
        return result;
    }

    static String history(OkHttpClient client, Lot lot) throws IOException
    {
        JsonArray rows = read(client, "timeseries?timestep=1h&id=" + lot.id)
            .getAsJsonObject().getAsJsonArray("data");
        return compare(rows, lot, System.currentTimeMillis() / 1000);
    }

    static String compare(JsonArray rows, Lot lot, long now)
    {
        java.util.TreeMap<Long, JsonObject> samples = new java.util.TreeMap<>();
        for (JsonElement el : rows)
        {
            JsonObject row = el.getAsJsonObject();
            long time = num(row, "timestamp");
            if (time <= now && time >= now - 168 * 3600) samples.put(time, row);
        }
        if (samples.isEmpty() || now - samples.lastKey() > 10800) return "Recent history unavailable.";
        int total = 0, matches = 0, missing = 0;
        for (long start : samples.keySet())
        {
            JsonObject row = samples.get(start);
            long low = num(row, "avgLowPrice");
            if (low == 0 || low > lot.buy || num(row, "lowPriceVolume") == 0
                || start + 21600 > samples.lastKey()) continue;
            total++;
            boolean seen = false;
            for (JsonObject next : samples.subMap(start, false, start + 21600, true).values())
            {
                if (num(next, "highPriceVolume") == 0 || num(next, "avgHighPrice") == 0) continue;
                seen = true;
                if (num(next, "avgHighPrice") >= lot.sell)
                {
                    matches++;
                    break;
                }
            }
            if (!seen) missing++;
        }
        return total == 0 ? "No qualifying bid hours in the last week." :
            matches + " of " + total + " qualifying bid hours reached the exit within 6h. "
            + missing + " lacked exit samples. Overlapping hourly averages, no fill guarantee.";
    }
}
