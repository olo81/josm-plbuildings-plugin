package org.openstreetmap.josm.plugins.plbuildings.utils;

import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.util.List;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.OsmPrimitive;
import org.openstreetmap.josm.data.osm.Way;
import org.openstreetmap.josm.tools.Logging;

public class BuildingsOverlapDetector {

    /**
     * Detects buildings overlapping by computing the intersection of the two polygons geometrically.
     * The polygons are clipped in a simple lon/lat coordinate space (the buildings are small enough
     * that the projection distortion cancels out in the area ratios). Unlike the former grid sampling
     * this works without a map projection and never produces NaN.
     *
     * @param building1 closed building, not multipolygon
     * @param building2 closed building, not multipolygon
     * @return percentage of buildings overlapping:
     *     <ul><li>0.00 if there is no intersection</li>
     *     <li>if crossing – the smaller intersection ratio of the two buildings</li>
     *     <li>if one building is completely inside the other – the percentage of the outer building
     *     covered by the inner one</li>
     *     <li>100.0 if both buildings are identical</li></ul>
     */
    public static double detect(OsmPrimitive building1, OsmPrimitive building2) {
        if (building1.isMultipolygon() || building2.isMultipolygon()) {
            throw new IllegalArgumentException("Buildings cannot be a multipolygon!");
        }
        Way b1 = (Way) building1;
        Way b2 = (Way) building2;
        if (!b1.isClosed() || !b2.isClosed()) {
            // An open way (e.g. an unfinished building outline with a building tag) has no area –
            // it cannot overlap anything, so skip it instead of failing the whole import.
            Logging.warn("Cannot detect overlapping – a building way is not closed. Skipping it.");
            return 0.0;
        }
        if (!b1.getBBox().intersects(b2.getBBox())) {
            return 0.0;
        }

        double area1 = polygonArea(b1.getNodes());
        double area2 = polygonArea(b2.getNodes());
        if (area1 <= 0 || area2 <= 0) {
            Logging.error("Cannot compute the building area – invalid polygon geometry.");
            return -1.0;
        }

        Area intersection = new Area(toPath(b1.getNodes()));
        intersection.intersect(new Area(toPath(b2.getNodes())));
        double both = areaOf(intersection);

        double b1Only = area1 - both;
        double b2Only = area2 - both;
        double epsilon = Math.max(area1, area2) * 1e-9;

        // 5 types of intersection
        if (both <= epsilon) {
            return 0.0;
        }
        // Same shape (actually a duplicated object)
        else if (b1Only <= epsilon && b2Only <= epsilon) {
            return 100.0;
        }
        // First building is completely inside the second
        else if (b1Only <= epsilon) {
            return both * 100.0 / (b2Only + both);
        }
        // Second building is completely inside the first
        else if (b2Only <= epsilon) {
            return both * 100.0 / (b1Only + both);
        }
        // Crossing
        else {
            double b1Overlapping = both * 100.0 / (b1Only + both);
            double b2Overlapping = both * 100.0 / (b2Only + both);
            return Math.min(b1Overlapping, b2Overlapping);
        }
    }

    /**
     * @return polygon area computed with the shoelace formula in lon/lat space (the last node of a
     *     closed way duplicates the first one and is skipped)
     */
    private static double polygonArea(List<Node> nodes) {
        if (nodes.size() < 4) {
            return 0;
        }
        double areaSum = 0;
        for (int i = 0; i < nodes.size() - 1; i++) {
            Node current = nodes.get(i);
            Node next = nodes.get(i + 1);
            areaSum += current.lon() * next.lat() - next.lon() * current.lat();
        }
        return Math.abs(areaSum) / 2.0;
    }

    private static Path2D toPath(List<Node> nodes) {
        Path2D.Double path = new Path2D.Double();
        boolean first = true;
        for (Node node : nodes) {
            if (first) {
                path.moveTo(node.lon(), node.lat());
                first = false;
            } else {
                path.lineTo(node.lon(), node.lat());
            }
        }
        path.closePath();
        return path;
    }

    private static double areaOf(Area area) {
        PathIterator iterator = area.getPathIterator(null);
        double[] coordinates = new double[6];
        double areaSum = 0;
        double startX = 0;
        double startY = 0;
        double previousX = 0;
        double previousY = 0;
        while (!iterator.isDone()) {
            switch (iterator.currentSegment(coordinates)) {
                case PathIterator.SEG_MOVETO:
                    startX = previousX = coordinates[0];
                    startY = previousY = coordinates[1];
                    break;
                case PathIterator.SEG_LINETO:
                    areaSum += previousX * coordinates[1] - coordinates[0] * previousY;
                    previousX = coordinates[0];
                    previousY = coordinates[1];
                    break;
                case PathIterator.SEG_CLOSE:
                    areaSum += previousX * startY - startX * previousY;
                    previousX = startX;
                    previousY = startY;
                    break;
                default:
                    // The intersection of straight polygons contains no curves – ignore them.
                    break;
            }
            iterator.next();
        }
        return Math.abs(areaSum) / 2.0;
    }
}
