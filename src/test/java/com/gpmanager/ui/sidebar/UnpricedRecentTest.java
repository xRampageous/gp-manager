package com.gpmanager;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import static org.junit.Assert.*;

public class UnpricedRecentTest {
    private static final long NOW=1_700_000_000_000L;

    private static Transaction row(long at,int id,String name,Quote source,long price) {
        return Tx.of(at,Kind.GAIN,Context.GENERIC,"",true,
                List.of(new Flow(id,name,1,price,price,source)));
    }

    private static Engine engine() {
        var engine=ReviewFixesTest.engine();engine.startCustom("Unloaded prices",NOW);return engine;
    }

    @Test public void ordinaryUnpricedItemsStayInLedgerWithoutCrowdingRecent() {
        var engine=engine();
        String[] names={"Iron dagger","Grain","Steel arrow"};
        for(int index=0;index<names.length;index++)engine.session().addTransaction(
                row(NOW+index,10_000+index,names[index],Quote.UNPRICED,0),2000,false);
        long revision=engine.revision();
        var snapshot=Live.capture(engine,NOW+100,LiveContext.NONE);
        assertTrue(snapshot.recent.isEmpty());
        var ledger=Ledger.capture(engine,NOW+100,Ledger.Entry.current());
        assertEquals(3,ledger.income.groups.size());
        assertTrue(ledger.income.groups.stream().allMatch(Semantics.Group::incomplete));
        assertEquals(3,engine.session().transactions().size());
        assertEquals(0,snapshot.net);assertEquals(revision,engine.revision());
        assertTrue(engine.session().transactions().stream().allMatch(value->value.flows().get(0).source()==Quote.UNPRICED));
    }

    @Test public void anExistingPriceReadyRefreshRevealsTheReceiptOnce() {
        var ready=new AtomicBoolean();
        var engine=new Engine(changes->{
            var flows=new ArrayList<Flow>();
            changes.forEach((id,quantity)->flows.add(new Flow(id,"Iron dagger",quantity,ready.get()?21:0,
                    ready.get()?21*quantity:0,ready.get()?Quote.GRAND_EXCHANGE:Quote.UNPRICED)));
            return flows;
        },new TransactionClassifier(),new GpManagerConfig(){});
        engine.startCustom("Price readiness",NOW);
        var receipt=row(NOW,10_000,"Iron dagger",Quote.UNPRICED,0);
        engine.session().addTransaction(receipt,2000,false);
        assertTrue(Live.capture(engine,NOW+100,LiveContext.NONE).recent.isEmpty());
        ready.set(true);engine.recheck();
        var snapshot=Live.capture(engine,NOW+200,LiveContext.NONE);
        assertEquals(1,snapshot.recent.size());assertFalse(snapshot.recent.get(0).unknown);
        assertEquals(21,snapshot.net);assertEquals(receipt.id(),snapshot.recent.get(0).receiptId);
        engine.recheck();
        assertEquals(1,engine.session().transactions().size());assertEquals(21,engine.metrics(NOW+300).net);
    }

    @Test public void knownZeroAndPricedReviewsRemainVisible() {
        var engine=engine();
        engine.session().addTransaction(row(NOW,10_000,"Known zero",Quote.NO_VALUE,0),2000,false);
        var review=new Transaction(NOW+1,Kind.UNCERTAIN,Context.GENERIC,"","Review",true,
                List.of(new Flow(526,"Bones",1,100,100,Quote.GRAND_EXCHANGE)),
                Confidence.UNCERTAIN,"No action evidence",null);
        engine.session().addTransaction(review,2000,false);
        var snapshot=Live.capture(engine,NOW+100,LiveContext.NONE);
        assertEquals(2,snapshot.recent.size());
        var zero=snapshot.recent.stream().filter(value->value.name.equals("Known zero")).findFirst().orElseThrow();
        assertFalse(zero.unknown);assertEquals("—",LivePage.valueText(zero));
        assertTrue(snapshot.recent.stream().anyMatch(value->"review".equals(value.tag)));
    }

    @Test public void hiddenUnpricedRowsDoNotUseUpTheRecentLimit() {
        var engine=engine();
        for(int index=0;index<35;index++) {
            engine.session().addTransaction(row(NOW+index,10_000+index,"Known "+index,Quote.GRAND_EXCHANGE,1),2000,false);
            engine.session().addTransaction(row(NOW+1000+index,20_000+index,"Unloaded "+index,Quote.UNPRICED,0),2000,false);
        }
        var snapshot=Live.capture(engine,NOW+2000,LiveContext.NONE);
        assertEquals(15,snapshot.recent.size());
        assertTrue(snapshot.recent.stream().allMatch(value->value.name.startsWith("Known ")));
        assertEquals(70,engine.session().transactions().size());assertEquals(35,snapshot.net);
    }

    @Test public void incompleteActionsKeepTheirKnownMoneyAndDetailedReceipt() {
        var engine=engine();
        var cast=Tx.of(NOW,Kind.CONSUMPTION,Context.GENERIC,"",true,List.of(
                new Flow(561,"Nature rune",-1,7,-7,Quote.GRAND_EXCHANGE),
                new Flow(554,"Fire rune",-1,0,0,Quote.UNPRICED)));
        cast.setAction(Verb.CAST);cast.setActionLabel(Label.of("High Level Alchemy"));
        engine.session().addTransaction(cast,2000,false);
        var snapshot=Live.capture(engine,NOW+100,LiveContext.NONE);
        assertTrue(snapshot.recent.isEmpty());assertEquals(-7,snapshot.net);
        var ledger=Ledger.capture(engine,NOW+100,Ledger.Entry.current());
        assertEquals(1,ledger.cost.groups.size());
        assertTrue(ledger.cost.groups.get(0).incomplete());assertEquals(-7,ledger.cost.total);
        assertEquals(-7,LedgerDetailProbe.cards(ledger.cost.groups.get(0)).get(0).knownSubtotal);
        assertEquals(Quote.UNPRICED,cast.flows().get(1).source());
    }
}
