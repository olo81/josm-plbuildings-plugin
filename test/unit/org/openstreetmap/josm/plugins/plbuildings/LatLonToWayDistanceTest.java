package org.openstreetmap.josm.plugins.plbuildings;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.openstreetmap.josm.data.coor.LatLon;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.Way;
import org.openstreetmap.josm.plugins.plbuildings.utils.LatLonToWayDistance;

public class LatLonToWayDistanceTest {
    @Test
    public void testSimpleWayWithVeryCloseNode() {
        LatLon latLon = new LatLon(0, 0);
        Way way = new Way();
        way.addNode(new Node(new LatLon(1, 0)));
        way.addNode(new Node(new LatLon(1, 5)));

        // The distance is returned in meters: 1 degree of latitude is about 111 km.
        double distance = LatLonToWayDistance.minDistance(latLon, way);
        assertTrue(distance > 100_000 && distance < 120_000);
    }

    @Test
    public void testSimpleWayWithVeryFarNodesButCloseLineAndItDoesNotMatter() {
        LatLon latLon = new LatLon(0, 0);
        Way way = new Way();
        way.addNode(new Node(new LatLon(-10, 0)));
        way.addNode(new Node(new LatLon(10, 0)));

        // The nearest node is 10 degrees away – about 1111 km.
        double distance = LatLonToWayDistance.minDistance(latLon, way);
        assertTrue(distance > 1_000_000);
    }
}
