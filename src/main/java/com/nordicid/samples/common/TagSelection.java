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
     * Returns an EPC from the command line of a sample.
     *
     * @param args  the command line, with or without the reader
     * @param index 0 for the first argument besides the reader
     * @return the EPC, or null if there is no such argument
     * @throws IllegalArgumentException if the argument is not an EPC
     */
    public static byte[] epcArgument(String[] args, int index) throws Exception {
        List<String> arguments = ReaderConnection.withoutReader(args);
        if (index >= arguments.size()) {
            return null;
        }
        // An EPC has whole words of 16 bits. A tag can have up to 31 of them, but the reader selects a tag by
        // at most 255 bits. hexStringToByteArray() does not notice wrong characters, so check them here.
        String text = arguments.get(index);
        if (!text.matches("([0-9A-Fa-f]{4}){1,15}")) {
            throw new IllegalArgumentException("Not a valid EPC: " + text
                    + "\nGive 4 to 60 hexadecimal digits. Their number must be divisible by 4.");
        }
        return NurApi.hexStringToByteArray(text);
    }

    /**
     * Finds the tag with the given EPC or, without one, the only tag in range.
     *
     * <p>It never selects one of several tags, because a sample could then write to the wrong one. This
     * includes an EPC that is only the start of others: the reader compares just the given digits, so a
     * command for the EPC E280 would go to any tag whose EPC starts with E280.
     *
     * <p>Two tags with the same EPC look like one tag here.
     *
     * @param wantedEpc the whole EPC, or null for the only tag in range
     * @return the EPC, or null if there is not exactly one such tag. The reason is then already printed.
     */
    public static byte[] select(NurApi api, byte[] wantedEpc) throws Exception {
        String wanted = wantedEpc == null ? "" : NurApi.byteArrayToHexString(wantedEpc);
        NurTagStorage tags = findTags(api);
        List<NurTag> matches = new ArrayList<>();
        for (int i = 0; i < tags.size(); i++) {
            if (tags.get(i).getEpcString().startsWith(wanted)) {
                matches.add(tags.get(i));
            }
        }
        if (matches.isEmpty()) {
            System.out.println("Tag not found. Move it closer to the reader.");
            return null;
        }

        NurTag tag = matches.get(0);
        boolean wholeEpc = wantedEpc == null || wanted.equals(tag.getEpcString());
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

    private static NurTagStorage findTags(NurApi api) throws Exception {
        api.clearIdBuffer(); // forget the tags of earlier inventories
        int found = 0;
        for (int i = 0; i < INVENTORIES; i++) {
            // In session S0, tags answer every time. In the others, a tag can stay quiet after an inventory.
            found += api.inventory(0, 0, NurApi.SESSION_S0).numTagsFound;
        }
        if (found > 0) { // fetchTags() throws an exception if there are no tags
            api.fetchTags();
        }
        return api.getStorage();
    }
}
