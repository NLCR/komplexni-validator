package nkp.pspValidator.gui;

import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * Poloha dialogu podle {@link AbstractDialog#positionOver}: nad oknem, z něhož se otevírá, a celý ve viditelné ploše
 * obrazovky. Očekávané souřadnice jsou spočítané ručně.
 */
public class DialogPositionTest {

    /** obrazovka 1920 x 1080, viditelná plocha bez pruhu nabídek (25 px nahoře) a Docku (70 px dole) */
    private static final Rectangle2D SCREEN = new Rectangle2D(0, 25, 1920, 985);

    private static void assertPosition(double x, double y, Point2D actual) {
        assertEquals("x", x, actual.getX(), 0.001);
        assertEquals("y", y, actual.getY(), 0.001);
    }

    @Test
    public void centeredOverOwner() {
        //vlastnik 1000 x 700 v bode (300, 200): stred (800, 550); dialog 600 x 400 -> (500, 350)
        Rectangle2D owner = new Rectangle2D(300, 200, 1000, 700);
        assertPosition(500, 350, AbstractDialog.positionOver(owner, SCREEN, 600, 400));
    }

    @Test
    public void withoutOwnerCenteredInVisibleArea() {
        //stred viditelne plochy (960, 517.5); dialog 600 x 400 -> (660, 317.5); ne (660, 340) jako u cele obrazovky
        assertPosition(660, 317.5, AbstractDialog.positionOver(null, SCREEN, 600, 400));
    }

    @Test
    public void dialogLargerThanOwnerMayReachOverItsEdges() {
        //vlastnik 400 x 300 v bode (700, 400): stred (900, 550); dialog 800 x 600 -> (500, 250)
        Rectangle2D owner = new Rectangle2D(700, 400, 400, 300);
        assertPosition(500, 250, AbstractDialog.positionOver(owner, SCREEN, 800, 600));
    }

    @Test
    public void shiftedBackFromRightAndBottomEdge() {
        //vlastnik u praveho dolniho rohu: stred (1800, 950); dialog 600 x 400 by zacinal (1500, 750) a koncil (2100, 1150)
        //-> posun na (1920 - 600, 1010 - 400) = (1320, 610)
        Rectangle2D owner = new Rectangle2D(1700, 900, 200, 100);
        assertPosition(1320, 610, AbstractDialog.positionOver(owner, SCREEN, 600, 400));
    }

    @Test
    public void shiftedBackFromLeftAndTopEdge() {
        //vlastnik u leveho horniho rohu: stred (100, 75); dialog 600 x 400 by zacinal (-200, -125) -> (0, 25)
        Rectangle2D owner = new Rectangle2D(0, 25, 200, 100);
        assertPosition(0, 25, AbstractDialog.positionOver(owner, SCREEN, 600, 400));
    }

    @Test
    public void exactlyAtTheEdgeIsNotShifted() {
        //dialog 600 x 400 nad vlastnikem 600 x 400 v bode (1320, 610) konci presne na okraji plochy (1920, 1010)
        Rectangle2D owner = new Rectangle2D(1320, 610, 600, 400);
        assertPosition(1320, 610, AbstractDialog.positionOver(owner, SCREEN, 600, 400));
        //o jeden bod dal uz se posune zpet
        Rectangle2D beyond = new Rectangle2D(1321, 611, 600, 400);
        assertPosition(1320, 610, AbstractDialog.positionOver(beyond, SCREEN, 600, 400));
    }

    @Test
    public void dialogLargerThanScreenStartsAtItsTopLeftCorner() {
        //dialog 2000 x 1200 se do plochy 1920 x 985 nevejde: zahlavi musi zustat dosazitelne -> (0, 25)
        Rectangle2D owner = new Rectangle2D(300, 200, 1000, 700);
        assertPosition(0, 25, AbstractDialog.positionOver(owner, SCREEN, 2000, 1200));
    }

    @Test
    public void secondScreenLeftOfPrimaryHasNegativeCoordinates() {
        //druha obrazovka vlevo od primarni: x od -2560 do 0, y od 0 do 1440
        Rectangle2D left = new Rectangle2D(-2560, 0, 2560, 1440);
        //vlastnik 1200 x 800 v bode (-2000, 300): stred (-1400, 700); dialog 600 x 400 -> (-1700, 500)
        Rectangle2D owner = new Rectangle2D(-2000, 300, 1200, 800);
        assertPosition(-1700, 500, AbstractDialog.positionOver(owner, left, 600, 400));
        //bez vlastnika uprostred teto obrazovky: stred (-1280, 720) -> (-1580, 520)
        assertPosition(-1580, 520, AbstractDialog.positionOver(null, left, 600, 400));
        //vlastnik presahuje pres pravy okraj na primarni obrazovku: dialog zustane cely na leve -> x nejvys 0 - 600
        Rectangle2D overlapping = new Rectangle2D(-300, 300, 1200, 800);
        assertPosition(-600, 500, AbstractDialog.positionOver(overlapping, left, 600, 400));
    }
}
