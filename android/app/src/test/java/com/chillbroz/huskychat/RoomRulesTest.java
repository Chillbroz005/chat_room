package com.chillbroz.huskychat;
import org.junit.Test;
import static org.junit.Assert.*;
public class RoomRulesTest {
 @Test public void previewDefaultsCannotRevealLockedRoom(){assertTrue(RoomRules.preview(true,false));assertFalse(RoomRules.preview(false,false));assertFalse(RoomRules.preview(true,true));}
 @Test public void timedMuteExpiresAndMentionExceptionIsExplicit(){assertFalse(RoomRules.alert(true,200,100,false,false));assertTrue(RoomRules.alert(true,200,201,false,false));assertFalse(RoomRules.alert(true,Long.MAX_VALUE,100,false,true));assertTrue(RoomRules.alert(true,Long.MAX_VALUE,100,true,true));assertFalse(RoomRules.alert(false,200,100,true,true));}
 @Test public void sortingIsPinnedThenLatestActivityWithStableTies(){assertTrue(RoomRules.compare(true,1,1,"A",false,999,999,"B")<0);assertTrue(RoomRules.compare(false,10,1,"A",false,20,1,"B")>0);assertTrue(RoomRules.compare(false,10,1,"A",false,10,1,"B")<0);}
 @Test public void mentionsMatchFullNamesAndNotUsernamePrefixes(){assertTrue(RoomRules.mentioned("hello @Alice Fox!","Alice Fox"));assertTrue(RoomRules.mentioned("@ALICE hello","alice"));assertFalse(RoomRules.mentioned("@alicex hello","alice"));assertFalse(RoomRules.mentioned("emailalice@example.com","example"));assertFalse(RoomRules.mentioned("hello",""));}
}
