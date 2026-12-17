package com.knmusic321.mcserverfinder.core;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Kiểm thử logic khoảng cổng đã quét (dấu ♡) — thuần Java, không phụ thuộc Android. */
public class ScannedRangesTest {

    @Test
    public void normalizeMergesOverlappingAndAdjacentRanges() {
        List<int[]> in = new ArrayList<int[]>();
        in.add(new int[] { 26499, 27000 });
        in.add(new int[] { 26900, 29870 });   // chồng lên khoảng đầu
        in.add(new int[] { 27500, 27600 });   // nằm gọn bên trong
        in.add(new int[] { 30000, 30100 });   // tách biệt (cách 29870 > 1)
        List<int[]> out = ScannedRanges.normalize(in);
        assertEquals(2, out.size());
        assertTrue(out.get(0)[0] == 26499 && out.get(0)[1] == 29870);
        assertTrue(out.get(1)[0] == 30000 && out.get(1)[1] == 30100);

        // liền kề cũng gộp: [1,5] + [6,10] → [1,10]
        List<int[]> adj = new ArrayList<int[]>();
        adj.add(new int[] { 1, 5 });
        adj.add(new int[] { 6, 10 });
        List<int[]> merged = ScannedRanges.normalize(adj);
        assertEquals(1, merged.size());
        assertTrue(merged.get(0)[0] == 1 && merged.get(0)[1] == 10);

        // đầu vào rỗng / null
        assertEquals(0, ScannedRanges.normalize(null).size());
        assertEquals(0, ScannedRanges.normalize(new ArrayList<int[]>()).size());
    }

    @Test
    public void coversChecksBoundsAndGaps() {
        List<int[]> r = ScannedRanges.normalize(Arrays.asList(new int[] { 26499, 29870 }));
        assertTrue(ScannedRanges.covers(r, 26499));   // đầu dải
        assertTrue(ScannedRanges.covers(r, 29870));   // cuối dải
        assertTrue(ScannedRanges.covers(r, 28000));   // giữa dải
        assertFalse(ScannedRanges.covers(r, 26498));  // ngoài đầu
        assertFalse(ScannedRanges.covers(r, 29871));  // ngoài cuối
        assertFalse(ScannedRanges.covers(null, 100));
        assertFalse(ScannedRanges.covers(new ArrayList<int[]>(), 100));
    }

    @Test
    public void addMergesNewRangeIntoExisting() {
        List<int[]> base = ScannedRanges.fromPorts(Arrays.asList(25565, 25566, 25570));
        assertEquals(2, base.size());
        // thêm [25567,25569] → nối [25565,25566] và chạm [25570] → gộp thành [25565,25570]
        List<int[]> after = ScannedRanges.add(base, 25567, 25569);
        assertEquals(1, after.size());
        assertTrue(after.get(0)[0] == 25565 && after.get(0)[1] == 25570);

        // khoảng rời nhau vẫn tách
        List<int[]> apart = ScannedRanges.add(base, 30000, 30100);
        assertEquals(3, apart.size());
    }

    @Test
    public void fromPortsCompressesContiguousAndDedupes() {
        List<int[]> r = ScannedRanges.fromPorts(
                Arrays.asList(25566, 25565, 25570, 25565, 31000, 31001));
        assertEquals(3, r.size());
        assertTrue(r.get(0)[0] == 25565 && r.get(0)[1] == 25566);
        assertTrue(r.get(1)[0] == 25570 && r.get(1)[1] == 25570);
        assertTrue(r.get(2)[0] == 31000 && r.get(2)[1] == 31001);

        assertEquals(0, ScannedRanges.fromPorts(null).size());
        assertEquals(0, ScannedRanges.fromPorts(new ArrayList<Integer>()).size());
    }
}
