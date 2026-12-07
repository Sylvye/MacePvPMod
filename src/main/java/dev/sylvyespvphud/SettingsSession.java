package dev.sylvyespvphud;

import java.io.IOException;
import java.lang.reflect.RecordComponent;

/** One isolated draft spanning every settings file. */
final class SettingsSession {
    private final PitchConfig originalPitch;
    private final DamageConfig originalDamage;
    private final AttributeSwapConfig originalSwap;
    private final SurvivalConfig originalSurvival;
    private final HudConfig originalHud;
    private final ReachOutlineConfig originalReach;
    private final VectorsConfig originalVectors;
    private final TrackerConfig originalTracker;
    private final PlayerOutlineConfig originalPlayerOutlines;
    private final ItemHighlightConfig originalItemHighlight;
    ItemHighlightConfig itemHighlight;
    PlayerOutlineConfig playerOutlines;
    PitchConfig pitch;
    DamageConfig damage;
    AttributeSwapConfig swap;
    SurvivalConfig survival;
    HudConfig hud;
    ReachOutlineConfig reach;
    VectorsConfig vectors;
    TrackerConfig tracker;
    int repotPreviewState;

    SettingsSession() {
        originalItemHighlight = itemHighlight = ItemHighlights.config();
        originalPlayerOutlines = playerOutlines = PlayerOutlines.config();
        originalPitch = pitch = SylvyesPvPHud.CONFIG.current();
        originalDamage = damage = SylvyesPvPHud.DAMAGE_CONFIG.current();
        originalSwap = swap = SylvyesPvPHud.ATTRIBUTE_SWAP_CONFIG.current();
        originalSurvival = survival = SylvyesPvPHud.SURVIVAL_CONFIG.current();
        originalHud = hud = SylvyesPvPHud.HUD_CONFIG.current();
        originalReach = reach = SylvyesPvPHud.REACH_OUTLINE_CONFIG.current();
        originalVectors = vectors = SylvyesPvPHud.VECTORS_CONFIG.current();
        originalTracker = tracker = SylvyesPvPHud.TRACKER_CONFIG.current();
    }

    boolean dirty() {
        return !itemHighlight.equals(originalItemHighlight) || !playerOutlines.equals(originalPlayerOutlines) || !pitch.equals(originalPitch) || !damage.equals(originalDamage) || !swap.equals(originalSwap)
                || !survival.equals(originalSurvival) || !hud.equals(originalHud) || !reach.equals(originalReach)
                || !vectors.equals(originalVectors) || !tracker.equals(originalTracker);
    }

    String validation() {
        try {
            itemHighlight.validated(); playerOutlines.validated(); pitch.validated(); damage.validated(); swap.validated(); survival.validated(); hud.validated(); reach.validated(); vectors.validated(); tracker.validated();
            String fall = DamageText.error(damage.fallTemplate(), false);
            if (!fall.isEmpty()) return "Damage Counter: " + fall;
            String hit = DamageText.error(damage.hitTemplate(), true);
            if (!hit.isEmpty()) return "Damage Counter: " + hit;
            String trackerText=CumulativeDamageText.error(damage.trackerTemplate());
            if(!trackerText.isEmpty())return "Damage Tracker: "+trackerText;
            String shieldTracker=CumulativeDamageText.error(damage.shieldTrackerTemplate());
            if(!shieldTracker.isEmpty())return "Shield Tracker: "+shieldTracker;
            String shieldHit=DamageText.error(damage.hitShieldTemplate(),true);
            if(!shieldHit.isEmpty())return "Shield Hit: "+shieldHit;
            if (survival.audioEndInterval() > survival.audioStartInterval()) return "Survival Instincts: critical gap exceeds threshold gap.";
            return "";
        } catch (IllegalArgumentException error) { return error.getMessage(); }
    }

    void apply() throws IOException {
        String error = validation();
        if (!error.isEmpty()) throw new IOException(error);
        SylvyesPvPHud.PROFILES.updateActive(new ProfileSettings(pitch, damage, swap, survival, hud, reach, vectors, tracker, playerOutlines, itemHighlight));
    }

    void discard() {
        // Draft-only session: nothing has reached a store yet.
    }

    @SuppressWarnings("unchecked")
    private static <T extends Record> T with(T record,String field,Object value) {
        try {
            RecordComponent[] parts=record.getClass().getRecordComponents();Object[] values=new Object[parts.length];Class<?>[] types=new Class<?>[parts.length];boolean found=false;
            for(int i=0;i<parts.length;i++){types[i]=parts[i].getType();values[i]=parts[i].getAccessor().invoke(record);if(parts[i].getName().equals(field)){values[i]=value;found=true;}}
            if(!found)throw new IllegalArgumentException("Unknown setting: "+field);
            return (T)record.getClass().getDeclaredConstructor(types).newInstance(values);
        } catch(ReflectiveOperationException e){throw new IllegalStateException("Could not update "+field,e);}
    }
    void itemHighlight(String field,Object value){itemHighlight=with(itemHighlight,field,value);}
    void playerOutlines(String field,Object value){playerOutlines=with(playerOutlines,field,value);}
    void pitch(String field,Object value){pitch=with(pitch,field,value);}
    void damage(String field,Object value){damage=with(damage,field,value);}
    void swap(String field,Object value){swap=with(swap,field,value);}
    void survival(String field,Object value){survival=with(survival,field,value);}
    void repot(String field,Object value){survival("repot",with(survival.repot(),field,value));}
    void repotAttention(String field,Object value){repot("attention",with(survival.repot().attention(),field,value));}
    void reach(String field,Object value){reach=with(reach,field,value);}
    void liquidSources(String field,Object value){reach("liquidSources",with(reach.liquidSources(),field,value));}
    void vectors(String field,Object value){vectors=with(vectors,field,value);}
    void tracker(String field,Object value){tracker=with(tracker,field,value);}

    void resetAll() {
        itemHighlight = ItemHighlightConfig.defaults();
        playerOutlines = PlayerOutlineConfig.defaults();
        pitch = PitchConfig.defaults(); damage = DamageConfig.defaults(); swap = AttributeSwapConfig.defaults();
        survival = SurvivalConfig.defaults(); hud = HudConfig.defaults(); reach = ReachOutlineConfig.defaults(); vectors = VectorsConfig.defaults(); tracker = TrackerConfig.defaults();
    }

    void toggle(int page) {
        if (page == 10) itemHighlight = itemHighlight.withEnabled(!itemHighlight.enabled());
        if (page == 9) playerOutlines = playerOutlines.withEnabled(!playerOutlines.enabled());
        if (page == 1) pitch = new PitchConfig(1,!pitch.enabled(),pitch.width(),pitch.thickness(),pitch.color(),pitch.opacity(),pitch.targetPitch(),pitch.sensitivity(),pitch.maxDisplacement(),pitch.thirdPerson());
        if (page == 2) damage = copyDamage(!damage.enabled());
        if (page == 3) swap = new AttributeSwapConfig(2,swap.visualEnabled(),swap.soundEnabled(),swap.soundId(),swap.weaponOnly(),swap.successfulHitOnly(),!swap.enabled());
        if (page == 4) survival = copySurvival(!survival.enabled());
        if (page == 5) reach = reach.withEnabled(!reach.enabled());
        if (page == 6) vectors = new VectorsConfig(2,!vectors.enabled(),vectors.reticleEnabled(),vectors.velocityEnabled(),vectors.elytraOnly(),vectors.spearOnly(),vectors.icon(),vectors.size(),vectors.color(),vectors.opacity(),vectors.stationaryThreshold(),vectors.velocityThreshold(),vectors.velocityTemplate(),vectors.velocityColors());
        if (page == 7) tracker = new TrackerConfig(4,!tracker.enabled(),tracker.radius(),tracker.opacity(),tracker.iconSize(),tracker.onlyWhenPlayerListHeld(),tracker.displayMode(),tracker.hideLocatorBar(),tracker.distanceScalingStrength(),tracker.showDistance(),tracker.hideDistantPlayers(),tracker.hideStartDistance(),tracker.maxVisiblePlayers(),tracker.placement(),tracker.nearFadeDistance());
    }

    boolean enabled(int page) { return switch(page) { case 10 -> itemHighlight.enabled(); case 9 -> playerOutlines.enabled(); case 1 -> pitch.enabled(); case 2 -> damage.enabled(); case 3 -> swap.enabled(); case 4 -> survival.enabled(); case 5 -> reach.enabled(); case 6 -> vectors.enabled(); case 7 -> tracker.enabled(); default -> true; }; }

    void reset(int page) {
        switch (page) { case 10 -> itemHighlight=ItemHighlightConfig.defaults(); case 9 -> playerOutlines=PlayerOutlineConfig.defaults(); case 1 -> pitch=PitchConfig.defaults(); case 2 -> damage=DamageConfig.defaults(); case 3 -> swap=AttributeSwapConfig.defaults(); case 4 -> survival=SurvivalConfig.defaults(); case 5 -> reach=ReachOutlineConfig.defaults(); case 6 -> vectors=VectorsConfig.defaults(); case 7 -> tracker=TrackerConfig.defaults(); case 8 -> hud=HudConfig.defaults(); default -> {} }
    }

    private DamageConfig copyDamage(boolean enabled) { return copyDamage(damage,enabled); }
    private DamageConfig copyDamage(DamageConfig d,boolean enabled) {
        return new DamageConfig(2,d.fallEnabled(),d.fallColor(),d.fallSize(),d.fallX(),d.fallY(),d.hitEnabled(),d.hitColor(),d.hitSize(),d.hitX(),d.hitY(),d.hitSeconds(),d.calculatedDamage(),d.fallTemplate(),d.hitTemplate(),d.fallThreshold(),d.fallColors(),d.hitColors(),d.maceEnabled(),d.spearEnabled(),d.swordAxeEnabled(),d.useEnemyGear(),d.boldCriticalDamage(),enabled,d.trackerEnabled(),d.trackerSeconds(),d.trackerTemplate(),d.trackerHudSeconds(),d.trackerHudAlwaysVisible(),d.shieldTrackerEnabled(),d.shieldTrackerTemplate(),d.hitShieldEnabled(),d.hitShieldTemplate());
    }
    private SurvivalConfig copySurvival(boolean enabled) { return copySurvival(survival,enabled); }
    private SurvivalConfig copySurvival(SurvivalConfig s,boolean enabled) {
        return new SurvivalConfig(2,s.retotemEnabled(),s.healingEnabled(),s.retotemText(),s.retotemColor(),s.retotemSize(),s.retotemX(),s.retotemY(),s.healthText(),s.healthColor(),s.saturationText(),s.saturationColor(),s.combinedText(),s.combinedColor(),s.healingSize(),s.healingX(),s.healingY(),s.healthPercent(),s.saturationThreshold(),s.harpVolume(),s.bassVolume(),s.harpPitch(),s.bassPitch(),s.audioStartInterval(),s.audioEndInterval(),s.healingItems(),s.saturationItems(),s.sounds(),s.damageIndicatorEnabled(),s.damageIndicatorThickness(),s.damageIndicatorOpacity(),s.damageIndicatorColor(),enabled,s.repot());
    }
}
