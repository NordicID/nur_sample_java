package com.nordicid.samples.common;

import com.nordicid.nurapi.NurApi;
import com.nordicid.nurapi.NurTag;
import com.nordicid.nurapi.NurTagStorage;

import java.util.ArrayList;
import java.util.List;

/** Selects the tag for the samples that read or write a single tag. */
public final class TagSelection {
    /** One inventory can miss a tag. With several, it is unlikely that a second tag stays unnoticed. */
    private static final int INVENTORIES = 5;

    private TagSelection() {
    }

    /**
     * Finds the tag with the EPC in the first argument or, without arguments, the only tag in range.
     *
     * <p>It never selects one of several tags, because a sample could then write to the wrong one. This
     * includes an EPC that is only the start of others: the reader compares just the given digits, so a
     * command for the EPC E280 would go to any tag whose EPC starts with E280.
     *
     * <p>Two tags with the same EPC look like one tag here.
     *
     * @param arguments the arguments of the sample without the reader
     * @return the EPC, or null if there is not exactly one such tag. The reason is then already printed.
     */
    public static byte[] select(NurApi api, List<String> arguments) throws Exception {
        String wanted = "";
        if (!arguments.isEmpty()) {
            byte[] epc = parseEpc(arguments.get(0));
            if (epc == null) {
                return null;
            }
            wanted = NurApi.byteArrayToHexString(epc);
        }

        List<NurTag> matches = new ArrayList<>();
        for (NurTag tag : findTags(api)) {
            if (tag.getEpcString().startsWith(wanted)) {
                matches.add(tag);
            }
        }
        if (matches.isEmpty()) {
            System.out.println("Tag not found. Move it closer to the reader.");
            return null;
        }
        NurTag tag = matches.get(0);
        boolean wholeEpc = wanted.isEmpty() || wanted.equals(tag.getEpcString());
        if (matches.size() > 1 || !wholeEpc) {
            System.out.println("Leave only one tag in range, or give the whole EPC of one as an argument:");
            for (NurTag match : matches) {
                System.out.println("  " + match.getEpcString());
            }
            return null;
        }
        System.out.println("Tag: " + tag.getEpcString());
        return tag.getEpc();
    }

    /** Returns the bytes of an EPC in hexadecimal, or null if it is not valid. The reason is then already printed. */
    public static byte[] parseEpc(String text) throws Exception {
        // hexStringToByteArray() does not notice wrong characters. An EPC has 1 to 31 words of 16 bits.
        if (!text.matches("([0-9A-Fa-f]{4}){1,31}")) {
            System.out.println("Not a valid EPC: " + text);
            System.out.println("An EPC has 4 to 124 hexadecimal digits, and their number is divisible by 4.");
            return null;
        }
        return NurApi.hexStringToByteArray(text);
    }

    private static List<NurTag> findTags(NurApi api) throws Exception {
        List<NurTag> tags = new ArrayList<>();
        api.clearIdBuffer(); // forget the tags of earlier inventories
        int found = 0;
        for (int i = 0; i < INVENTORIES; i++) {
            // In session S0, tags answer every time. In the others, a tag can stay quiet after an inventory.
            found += api.inventory(0, 0, NurApi.SESSION_S0).numTagsFound;
        }
        if (found > 0) { // fetchTags() throws an exception if there are no tags
            api.fetchTags();
            NurTagStorage storage = api.getStorage();
            for (int i = 0; i < storage.size(); i++) {
                tags.add(storage.get(i));
            }
        }
        return tags;
    }
}
