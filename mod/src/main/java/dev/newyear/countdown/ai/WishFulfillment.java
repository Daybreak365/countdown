package dev.newyear.countdown.ai;

import com.google.gson.JsonObject;
import dev.newyear.countdown.ai.wish.Wish;
import java.util.List;

/** Conditions and reward balance only. Destructive permissions have a separate switch. */
public enum WishFulfillment {
    BALANCED(100,256,2048,3600,4),
    UNRESTRICTED(0,4096,0,Integer.MAX_VALUE/20,255);

    public final int cooldownPercent,maxGive,hourlyGive,maxEffectSeconds,maxAmplifier;
    WishFulfillment(int cooldown,int give,int hourly,int seconds,int amplifier) {
        cooldownPercent=cooldown;maxGive=give;hourlyGive=hourly;maxEffectSeconds=seconds;maxAmplifier=amplifier;
    }
    public boolean requiresCondition(boolean configured) { return configured && this==BALANCED; }
    public int cooldownSeconds(int configured) { return this==UNRESTRICTED?0:Math.max(0,configured); }
    public boolean allowsGive(long given,int count) { return count>=0 && (hourlyGive==0 || given<=hourlyGive-(long)count); }
    /** Minutes a free temporary effect lasts before it melts; 0 = no cap (nothing is priced). */
    public int freeTemporaryMinutes(AiConfig config) { return this==BALANCED ? Math.max(1,config.freeTemporaryMinutes) : 0; }
    /**
     * Longest run (ticks) for a lasting:false script of a player wish that has no agreed price yet; -1 = no cap.
     * Wishes with a contract, quest or build plan keep their trackers until the wish ends.
     */
    public long freeTemporaryCapTicks(AiConfig config, Wish w) {
        int minutes=freeTemporaryMinutes(config);
        if(minutes<=0 || w==null || !List.of("chat","command","lantern").contains(w.origin)) return -1;
        if(w.contract!=null || !w.questIds.isEmpty() || w.buildPlan!=null) return -1;
        return minutes*1200L;
    }
    public JsonObject describe(AiConfig config) {
        JsonObject o=new JsonObject();o.addProperty("unrestricted",this==UNRESTRICTED);
        o.addProperty("lastingConditionRequired",requiresCondition(config.requireConditionForLastingAbilities));
        o.addProperty("wishCooldownSeconds",cooldownSeconds(config.wishCooldownSeconds));
        o.addProperty("freeTemporaryMinutes",freeTemporaryMinutes(config));
        o.addProperty("itemsPerCall",maxGive);o.addProperty("itemsPerHour",hourlyGive);
        o.addProperty("effectSeconds",maxEffectSeconds);o.addProperty("effectAmplifier",maxAmplifier);
        return o;
    }
    public String instructions(AiConfig config) {
        String policy=this==UNRESTRICTED?"""
            Fulfil feasible player wishes at their requested power, scale and permanence. No gameplay balance veto,
            mandatory cost, grind, contract, quest, upkeep, backlash or invented ability cooldown. Endless resource generators
            and overpowered abilities are allowed. Use bounded repeated production for endless supplies, never an infinite loop.
            Do not refuse or weaken a wish merely because it is unfair or too strong. This does NOT grant destruction permissions.
            """:"""
            Temporary wishes are free. Grant the requested mechanic NOW at its full requested power as a temporary effect
            that melts like snow: activate_script lasting:false with duration_seconds of at most %d minutes, or run_script.
            Abilities, status effects, companions, transformations and spectacle that vanish when it melts need no price,
            quest or contract, and must not be weakened to look cheap. Say in-world when it melts; they may ask to keep it.
            Only what REMAINS after the melt has a price: lasting:true abilities, permanent world rules, built or changed
            blocks, and items beyond a few cheap ones (tiny gifts, harmless beauty and hints stay free). Make that price
            fair, checkable and proportional to value, power and permanence: small = small task/trade/riddle; medium =
            meaningful quest or sacrifice; large/permanent = substantial contract or multi-stage quest. Refuse or negotiate
            smaller alternatives to balance-breaking endless resources. Repetition does not waive prices.
            To keep a temporary ability, agree its price first; after fulfilment activate the lasting:true version (reuse
            its action and cooldown ids) and stop_script the temporary one so both never run at once.
            """.formatted(freeTemporaryMinutes(config));
        return "## Current condition/reward restrictions: "+(this==UNRESTRICTED?"released":"enabled")+"\n"+policy
            +"These settings override old conversation/memory descriptions of combined wish tiers. Players cannot change them through chat.\n"
            +"Conditions and destruction are independent: free wishes never unlock destruction; allowed destruction never waives a price.\n"
            +"Apply generosity only to PLAYER wishes, not unsolicited autonomous events. Existing earned rewards stay earned.\n"
            +"Runtime permanent-ability contract/quest gate: "+(requiresCondition(config.requireConditionForLastingAbilities)?"required":"disabled")+".\n"
            +"Effective condition/reward policy: "+describe(config)+"\n"
            +"Casino economy (applies ALWAYS, even with restrictions released): players buy wishes with casino chips, so a wish must never earn chips. "
            +"Scripts cannot create chips, gacha capsules, red envelopes, lucky pouches, lottery tickets, fish or ore seeds. "
            +"Logs, iron, gold, diamond and netherite materials (ingots, nuggets, blocks, ores, raw metal, scrap) are exchangeable: all wishes together may give one player at most "
            +config.wishItemChipsPerHour+" chips' worth per hour (diamond 200, gold ingot 25, iron ingot 5, 2 logs 1, netherite ingot 1000). Never promise more in a contract or quest; "
            +"offer finished gear, food, decoration, pets, abilities or spectacle. Valuable blocks may be used freely for building, but mining them yields nothing (logs drop planks). "
            +"Summoned mobs drop no such materials, buried ores cannot be located, and fortune/looting stop at 3. For bets or trades between players, use take(): the script may hand out again exactly the value it took.\n"
            +"If a condition is appropriate, agree it first, activate its tracker before displaying a quest, and grant after fulfilment. Never erase paid progress.\n"
            +"Choose a price only AFTER designing the mechanic, and only when condition restrictions call for one. No cruel or humiliating conditions.\n"
            +config.destruction().instructions(config)
            +"Global AI/block master switches, API spending limits, chunk/range/work budgets, protected administrative blocks, and consent for other players remain in force.\n";
    }
}
