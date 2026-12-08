package br.com.mosaicotv;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;

/** Unit tests for unified favorites: a move in the unified list really
 * reorders the underlying collections, and favorites whose channel left the
 * catalog or whose list is gone are reported, never silently deleted. */
public class UnifiedFavoriteOrderTest {

    @Test
    public void crossTypeMoveReordersIptvFavorites() {
        List<String> unified = Arrays.asList("iptv:B", "news:AR:TN", "iptv:A");
        List<String> own = Arrays.asList("iptv:A", "iptv:B");
        assertEquals(Arrays.asList("iptv:B", "iptv:A"),
                UnifiedFavoriteOrder.reorderByUnified(unified, own));
    }

    @Test
    public void relativeOrderIsPreservedWhenNothingCrosses() {
        List<String> unified = Arrays.asList("iptv:A", "news:AR:TN", "iptv:B");
        List<String> own = Arrays.asList("iptv:A", "iptv:B");
        assertEquals(Arrays.asList("iptv:A", "iptv:B"),
                UnifiedFavoriteOrder.reorderByUnified(unified, own));
    }

    @Test
    public void idsMissingFromUnifiedKeepOrderAtTheEnd() {
        List<String> unified = Arrays.asList("iptv:B", "news:AR:TN");
        List<String> own = Arrays.asList("iptv:A", "iptv:B", "iptv:C");
        assertEquals(Arrays.asList("iptv:B", "iptv:A", "iptv:C"),
                UnifiedFavoriteOrder.reorderByUnified(unified, own));
    }

    @Test
    public void duplicateUnifiedIdsDoNotDuplicateEntries() {
        List<String> unified = Arrays.asList("iptv:A", "iptv:A", "iptv:B");
        List<String> own = Arrays.asList("iptv:A", "iptv:B");
        assertEquals(Arrays.asList("iptv:A", "iptv:B"),
                UnifiedFavoriteOrder.reorderByUnified(unified, own));
    }

    @Test
    public void emptyUnifiedKeepsOriginalOrder() {
        List<String> own = Arrays.asList("iptv:A", "iptv:B");
        assertEquals(own, UnifiedFavoriteOrder.reorderByUnified(Collections.emptyList(), own));
    }

    @Test
    public void emptyOwnStaysEmpty() {
        assertEquals(Collections.emptyList(), UnifiedFavoriteOrder.reorderByUnified(
                Arrays.asList("iptv:A", "news:AR:TN"), Collections.emptyList()));
    }

    @Test
    public void orphansAreStoredIdsMissingFromAvailable() {
        List<String> stored = Arrays.asList("AR:TN", "CL:CHV", "BR:GLOBO");
        List<String> available = Arrays.asList("AR:TN");
        assertEquals(Arrays.asList("CL:CHV", "BR:GLOBO"),
                UnifiedFavoriteOrder.orphans(stored, available));
    }

    @Test
    public void noOrphansWhenEverythingResolves() {
        assertEquals(Collections.emptyList(), UnifiedFavoriteOrder.orphans(
                Arrays.asList("AR:TN", "CL:CHV"), Arrays.asList("AR:TN", "CL:CHV")));
    }

    @Test
    public void noOrphansWhenNothingIsStored() {
        assertEquals(Collections.emptyList(), UnifiedFavoriteOrder.orphans(
                Collections.emptyList(), Arrays.asList("AR:TN")));
    }

    @Test
    public void everythingIsOrphanWhenNothingIsAvailable() {
        List<String> stored = Arrays.asList("AR:TN", "CL:CHV");
        assertEquals(stored, UnifiedFavoriteOrder.orphans(stored, Collections.emptyList()));
    }
}
