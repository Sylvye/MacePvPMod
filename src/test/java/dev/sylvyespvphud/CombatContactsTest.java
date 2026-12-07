package dev.sylvyespvphud;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CombatContactsTest {
    final UUID target=UUID.randomUUID(),other=UUID.randomUUID();
    @Test void sendingAttemptsNeverClaimsAnOutcome(){
        var q=new CombatContacts<Double>();q.add(1,target,0,2000,18.0);
        assertTrue(q.pending(target,1));assertFalse(q.entries().getFirst().claimed);
    }
    @Test void uniqueSnapshotCanEstimateButDifferentPendingEstimatesCannot(){
        var q=new CombatContacts<Double>();q.add(1,target,0,2000,18.0);q.add(2,target,1,2000,.7);
        var first=q.claim(target,100,a->true,false);assertEquals(1,first.anchor().id);assertTrue(Double.isNaN(first.estimate(a->a)));
        var second=q.claim(target,150,a->true,false);assertEquals(2,second.anchor().id);
        assertTrue(Double.isNaN(second.estimate(a->a)),"Consuming an ordered slot does not make the surviving guess certain");
    }
    @Test void EquivalentSnapshotsAllowAnEstimateWithoutGuessingASwing(){
        var q=new CombatContacts<Double>();q.add(1,target,0,2000,7.0);q.add(2,target,1,2000,7.0);
        assertEquals(7,q.claim(target,100,a->true,false).estimate(a->a));
    }
    @Test void sourceBoundHealthCanStillUseAContestedAttemptButAnonymousBlockCannot(){
        var q=new CombatContacts<Double>();q.add(1,target,0,2000,6.0);q.contested(target);
        assertNull(q.claim(target,100,a->true,true));assertNotNull(q.claim(target,100,a->true,false));
    }
    @Test void targetsAndExpirationAreIndependent(){
        var q=new CombatContacts<Double>();q.add(1,target,0,100,18.0);q.add(2,target,90,2000,6.0);q.add(3,other,90,2000,8.0);
        assertEquals(6,q.claim(target,101,a->true,false).estimate(a->a));
        assertEquals(8,q.claim(other,101,a->true,false).estimate(a->a));assertNull(q.claim(target,101,a->true,false));
    }
    @Test void historyRemainsBoundedDuringSilenceAndContinuousCombat(){
        var q=new CombatContacts<Integer>();for(int i=0;i<10000;i++)q.add(i,target,i,6000,i);
        assertEquals(CombatContacts.PER_TARGET,q.entries().size());
        for(int i=10000;i<11000;i++){q.add(i,target,i,6000,i);assertNotNull(q.claim(target,i,a->true,false));}
        assertTrue(q.entries().size()<=CombatContacts.PER_TARGET);
    }
}
