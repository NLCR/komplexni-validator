package nkp.pspValidator.gui;

import javafx.scene.Group;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.transform.Scale;

/**
 * Ikona aplikace pro modrý podklad (hlavičky dialogů, pruh nabídky): bílý dokument se zeleným razítkem v bílém lemu.
 * Kreslí se z tvarů, aby byla ostrá v každé velikosti. Na světlém podkladu se dál používá modrá ikona
 * z {@code /img/appIcon}.
 */
public class BrandIcon extends Group {

    /** Strana čtverce, ve kterém je ikona nakreslená. */
    private static final double DESIGN_SIZE = 48;

    private final Scale scale = new Scale(1, 1);
    private double size = DESIGN_SIZE;

    public BrandIcon() {
        this(DESIGN_SIZE);
    }

    public BrandIcon(double size) {
        Rectangle box = new Rectangle(DESIGN_SIZE, DESIGN_SIZE, Color.TRANSPARENT);
        SVGPath document = new SVGPath();
        document.setContent("M7 2h23l10 10v34H7z");
        document.setFill(Color.WHITE);
        Circle stamp = new Circle(31, 32, 13.5, Color.web("#2e7d32"));
        stamp.setStroke(Color.WHITE);
        stamp.setStrokeWidth(3.4);
        SVGPath check = new SVGPath();
        check.setContent("M23 32.5l5.8 5.8 10.4-11.8");
        check.setFill(null);
        check.setStroke(Color.WHITE);
        check.setStrokeWidth(5);
        check.setStrokeLineCap(StrokeLineCap.ROUND);
        check.setStrokeLineJoin(StrokeLineJoin.ROUND);
        Group shapes = new Group(box, document, stamp, check);
        shapes.getTransforms().add(scale);
        getChildren().add(shapes);
        setMouseTransparent(true);
        setSize(size);
    }

    /** Strana ikony v pixelech. */
    public double getSize() {
        return size;
    }

    public void setSize(double size) {
        this.size = size;
        scale.setX(size / DESIGN_SIZE);
        scale.setY(size / DESIGN_SIZE);
    }
}
