package io.github.nanamimanatsu.mceft;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StashTypeTest {
    @Test void rasterizesAtFramebufferResolution() {
        assertEquals(11, StashType.pixels(12,0.75f));
        assertEquals(12, StashType.pixels(12,1));
        assertEquals(16, StashType.pixels(12,2560f/1920));
        assertEquals(20, StashType.pixels(15,2560f/1920));
        assertEquals(96, StashType.pixels(28,5));
    }

    @Test void countsAndPercentagesFitOneCellWithTransparentAntialiasedEdges() {
        var type = new StashType();
        for (int px : new int[]{11,12,16}) {
            for (String value : new String[]{"72%","60/60","8"}) {
                var line = type.raster(value,px);
                assertNotNull(line);
                assertTrue(line.width()>0 && line.width()<=px*4);
                var mask = line.mask();
                assertEquals(0,mask.getRGB(0,0)>>>24);
                boolean partial = false;
                for (int y=0;y<mask.getHeight();y++) for (int x=0;x<mask.getWidth();x++) {
                    int a=mask.getRGB(x,y)>>>24;
                    if (a>0 && a<255) partial=true;
                }
                assertTrue(partial);
            }
        }
    }

    @Test void mixedLabelsUseActualAdvancesOrFallBackWhenMissing() {
        var type = new StashType();
        var name = type.raster("电池",12);
        var label = type.raster("电池 72%",12);
        if (name==null) assertNull(label);
        else {
            assertNotNull(label);
            assertTrue(label.width()>name.width());
            assertEquals(label.width(),type.raster("电池 72%",12).width());
        }
        assertNull(type.raster(Character.toString(0x10ffff),12));
        assertNull(type.raster("x".repeat(513),12));
        assertNull(type.raster("x",0));
    }
}
