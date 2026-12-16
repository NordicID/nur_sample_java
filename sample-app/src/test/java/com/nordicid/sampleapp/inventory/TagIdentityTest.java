package com.nordicid.sampleapp.inventory;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TagIdentityTest {
    private static final String EPC = "112233445566778899AABBCC";
    private static final String TID = "E28011B02000000000000001";

    @Test
    void separatesTheTid() throws Exception {
        assertEquals(new TagIdentity(EPC, TID, 0x3000), TagIdentity.of(tag(EPC + TID, 0x6000), true));
    }

    @Test
    void separatesTheTidThatThePcDoesNotCount() throws Exception {
        assertEquals(new TagIdentity(EPC, TID, 0x3000), TagIdentity.of(tag(EPC + TID, 0x3000), true));
    }

    @Test
    void keepsTheOtherBitsOfThePc() throws Exception {
        assertEquals(0x1234, TagIdentity.of(tag("1122" + "3344" + TID, 0x4234), true).pc());
    }

    @Test
    void acceptsATagWithoutFastId() throws Exception {
        assertEquals(new TagIdentity(EPC, "", 0x3000), TagIdentity.of(tag(EPC, 0x3000), true));
        assertEquals(new TagIdentity(EPC + EPC, "", 0x6000), TagIdentity.of(tag(EPC + EPC, 0x6000), true));
    }

    @Test
    void doesNotTakeAnEpcForATid() throws Exception {
        assertEquals(new TagIdentity(TID, "", 0x3000), TagIdentity.of(tag(TID, 0x3000), true));
    }

    @Test
    void changesNothingWithoutFastId() throws Exception {
        assertEquals(new TagIdentity(EPC + TID, "", 0x6000), TagIdentity.of(tag(EPC + TID, 0x6000), false));
    }

    private static NurTag tag(String epc, int pc) throws Exception {
        return new NurTag(0, -50, 50, 866300, pc, 0, 0, NurApi.hexStringToByteArray(epc));
    }
}
