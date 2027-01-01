package org.openstreetmap.josm.plugins.plbuildings.utils;

import org.openstreetmap.josm.data.coor.LatLon;
import org.openstreetmap.josm.data.osm.Way;


public class LatLonToWayDistance {
    /**
     * It uses a naive algorithm and measures the geodesic distance to each node (walls are not
     * considered). Unlike LatLon.distance(), greatCircleDistance() does not require a map projection,
     * so it also works when no projection is set (e.g. in unit tests).
     *
     * @return min distance to any way's node, Double.MAX_VALUE if the way has no nodes or 0 when the
     *     reference point is null (then the caller picks the first way)
     */
    public static double minDistance(LatLon latLon, Way way) {
        if (latLon == null) {
            return 0;
        }
        return way.getNodes()
            .stream()
            .mapToDouble(node -> node.getCoor().greatCircleDistance(latLon))
            .min()
            .orElse(Double.MAX_VALUE);
    }
}
