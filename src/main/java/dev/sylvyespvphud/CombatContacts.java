package dev.sylvyespvphud;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/** Pending attempts and their attribution uncertainty, independent of Minecraft/HUD state. */
final class CombatContacts<T> {
    static final int LIMIT=256,PER_TARGET=32;
    static final class Attempt<T> {
        final long id,created,expires;
        final UUID target;
        final T value;
        boolean claimed,contested,unknown;
        List<T> possibilities;
        Attempt(long id,UUID target,long created,long expires,T value){
            this.id=id;this.target=target;this.created=created;this.expires=expires;this.value=value;possibilities=List.of(value);
        }
    }
    record Selection<T>(Attempt<T> anchor,List<T> possibilities,int pending,boolean unknown) {
        double estimate(ToDoubleFunction<T> calculation) {
            if(unknown)return Double.NaN;
            double amount=Double.NaN;
            for(var value:possibilities){
                double next=calculation.applyAsDouble(value);
                if(!Double.isFinite(next)||next<0)return Double.NaN;
                if(Double.isFinite(amount)&&Math.abs(amount-next)>1e-6)return Double.NaN;
                amount=next;
            }
            return amount;
        }
        boolean unique(){return !unknown&&pending==1&&possibilities.size()==1;}
    }
    private final LinkedHashMap<Long,Attempt<T>> attempts=new LinkedHashMap<>();
    void add(long id,UUID target,long created,long retention,T value){
        expire(created);
        if(attempts.containsKey(id))return;
        while(attempts.values().stream().filter(a->a.target.equals(target)).count()>=PER_TARGET)
            attempts.values().remove(attempts.values().stream().filter(a->a.target.equals(target)).findFirst().orElseThrow());
        while(attempts.size()>=LIMIT)attempts.remove(attempts.keySet().iterator().next());
        attempts.put(id,new Attempt<>(id,target,created,created+retention,value));
    }
    List<Attempt<T>> entries(){return List.copyOf(attempts.values());}
    Selection<T> claim(UUID target,long now,Predicate<T> eligible,boolean requireUncontested){
        expire(now);
        var candidates=attempts.values().stream().filter(a->a.target.equals(target)&&!a.claimed&&a.created<=now
                &&(!requireUncontested||!a.contested)&&eligible.test(a.value)).toList();
        if(candidates.isEmpty())return null;
        var domain=new ArrayList<T>();boolean unknown=false;
        for(var candidate:candidates){
            unknown|=candidate.unknown;
            for(var value:candidate.possibilities)if(!domain.contains(value)){
                if(domain.size()<PER_TARGET)domain.add(value);else unknown=true;
            }
        }
        // An ordered slot is bookkeeping, not proof of which swing caused it.
        // Bounded ambiguity survives consumption instead of becoming a weak-hit guess.
        if(candidates.size()>1)for(var candidate:candidates){candidate.possibilities=List.copyOf(domain);candidate.unknown=unknown;}
        var first=candidates.getFirst();first.claimed=true;
        return new Selection<>(first,List.copyOf(domain),candidates.size(),unknown);
    }
    boolean pending(UUID target,long now){return attempts.values().stream().anyMatch(a->a.target.equals(target)&&!a.claimed&&a.expires>now);}
    void contested(UUID target){for(var a:attempts.values())if(a.target.equals(target)&&!a.claimed)a.contested=true;}
    void expire(long now){attempts.values().removeIf(a->a.expires<=now);}
    void remove(UUID target){attempts.values().removeIf(a->a.target.equals(target));}
    void clear(){attempts.clear();}
}
