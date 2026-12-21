package dev.forgecompanion;

import net.runelite.api.Experience;
import net.runelite.api.Skill;

final class Method
{
    final Skill skill;
    final String name, guide, quest;
    final int min, output, trip;
    final int[] rates, inputs;
    final double xp;
    final boolean tick;

    Method(Skill skill, String name, int min, int[] rates, String guide, double xp,
           int[] inputs, int output, int trip, String quest, boolean tick)
    {
        this.skill = skill;
        this.name = name;
        this.min = min;
        this.rates = rates;
        this.guide = guide;
        this.xp = xp;
        this.inputs = inputs;
        this.output = output;
        this.trip = trip;
        this.quest = quest;
        this.tick = tick;
    }

    double rate(int level)
    {
        if (level <= rates[0]) return rates[1];
        for (int i = 2; i < rates.length; i += 2)
        {
            if (level <= rates[i])
            {
                double fraction = (double)(level - rates[i - 2]) / (rates[i] - rates[i - 2]);
                return rates[i - 1] + fraction * (rates[i + 1] - rates[i - 1]);
            }
        }
        return rates[rates.length - 1];
    }

    String gate(ForgeData data, int level)
    {
        if (level < min) return skill.getName() + " " + min;
        String status = data.quests.getOrDefault(quest, data.unlocks.get(quest));
        if (!quest.isEmpty() && !"FINISHED".equals(status)
            && !("Perilous Moons".equals(quest) && "IN_PROGRESS".equals(status)))
        {
            return "Check " + quest;
        }
        if (name.startsWith("Barbarian"))
        {
            int need = level >= 70 ? 45 : level >= 58 ? 30 : 15;
            if (data.levels.getOrDefault(Skill.STRENGTH, 1) < need
                || data.levels.getOrDefault(Skill.AGILITY, 1) < need) return "Strength and Agility " + need;
        }
        if (name.startsWith("Teaks · 1.5") && data.levels.getOrDefault(Skill.FARMING, 1) < 35) return "Farming 35";
        return "";
    }

    static final class Estimate
    {
        final Method method;
        double hours;
        long sets, wages;
        Long cost;
        Estimate(Method method) { this.method = method; }
    }

    Estimate estimate(int level, int base, int target, int pace, int sample, Market market, long now)
    {
        Estimate e = new Estimate(this);
        double raw = 0;
        double multiplier = sample > 0 ? sample * 12.0 / rate(level) : pace / 100.0;
        for (int i = level; i < target; i++)
        {
            int gap = Experience.getXpForLevel(i + 1) - Math.max(base, Experience.getXpForLevel(i));
            double time = gap / rate(i);
            e.hours += time / multiplier;
            if (skill == Skill.COOKING) raw += time * (tick ? 5000 : i <= 96 ? 1385 : 1435);
        }
        if (xp == 0) return e;
        long made = (long)Math.ceil((Experience.getXpForLevel(target) - base) / xp);
        e.sets = Math.max(made, (long)Math.ceil(raw));
        if (trip > 0) e.wages = 10000L * (long)Math.ceil(e.sets * inputs[1] / (trip * 8.0));
        if (market == null) return e;
        long total = e.wages;
        for (int j = 0; j < inputs.length; j += 2)
        {
            long price = market.price(inputs[j], true, now);
            if (price <= 0) return e;
            total += price * e.sets * inputs[j + 1];
        }
        if (output > 0)
        {
            long price = market.price(output, false, now);
            if (price <= 0) return e;
            total -= (price - Market.tax(price)) * made;
        }
        e.cost = total;
        return e;
    }
}
