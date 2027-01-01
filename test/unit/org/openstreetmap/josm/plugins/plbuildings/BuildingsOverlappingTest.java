package org.openstreetmap.josm.plugins.plbuildings;

import static org.openstreetmap.josm.plugins.plbuildings.ImportUtils.importOsmFile;
import static org.openstreetmap.josm.plugins.plbuildings.utils.BuildingsOverlapDetector.detect;

import java.io.File;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openstreetmap.josm.data.coor.LatLon;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.Way;
import org.openstreetmap.josm.data.projection.ProjectionRegistry;
import org.openstreetmap.josm.data.projection.Projections;

public class BuildingsOverlappingTest {
    @BeforeEach
    public void setUp() {
        ProjectionRegistry.setProjection(Projections.getProjectionByCode("EPSG:4326"));
        // System.out.println(ProjectionRegistry.getProjection()); -- Prints: WGS 84
    }

    @Test
    public void testCrossOverlappingOver50percent() {
        DataSet ds = importOsmFile(new File("test/data/overlapping/crossing_over_50.osm"), "");
        Assertions.assertNotNull(ds);

        Way b1 = ds.getWays().stream().filter(w -> w.hasTag("name", "1")).findFirst().orElse(null);
        Way b2 = ds.getWays().stream().filter(w -> w.hasTag("name", "2")).findFirst().orElse(null);
        Assertions.assertNotNull(b1);
        Assertions.assertNotNull(b2);

        Assertions.assertTrue(detect(b1, b2) > 50.);
    }

    @Test
    public void testCrossOverlappingSecondOverlappedAbout20percent() {
        DataSet ds = importOsmFile(new File("test/data/overlapping/crossing_about_20.osm"), "");
        Assertions.assertNotNull(ds);

        Way b1 = ds.getWays().stream().filter(w -> w.hasTag("name", "1")).findFirst().orElse(null);
        Way b2 = ds.getWays().stream().filter(w -> w.hasTag("name", "2")).findFirst().orElse(null);
        Assertions.assertNotNull(b1);
        Assertions.assertNotNull(b2);

        Assertions.assertEquals(25., detect(b1, b2), 5);
        Assertions.assertEquals(25., detect(b2, b1), 5);
    }


    @Test
    public void testFirstInSecondOverlappingOver50percent() {
        DataSet ds = importOsmFile(new File("test/data/overlapping/first_in_second_over_50.osm"), "");
        Assertions.assertNotNull(ds);

        Way b1 = ds.getWays().stream().filter(w -> w.hasTag("name", "1")).findFirst().orElse(null);
        Way b2 = ds.getWays().stream().filter(w -> w.hasTag("name", "2")).findFirst().orElse(null);
        Assertions.assertNotNull(b1);
        Assertions.assertNotNull(b2);

        Assertions.assertTrue(detect(b1, b2) > 50.);
    }

    @Test
    public void testSecondInFirstOverlappingOver50percent() {
        DataSet ds = importOsmFile(new File("test/data/overlapping/second_in_first_over_50.osm"), "");
        Assertions.assertNotNull(ds);

        Way b1 = ds.getWays().stream().filter(w -> w.hasTag("name", "1")).findFirst().orElse(null);
        Way b2 = ds.getWays().stream().filter(w -> w.hasTag("name", "2")).findFirst().orElse(null);
        Assertions.assertNotNull(b1);
        Assertions.assertNotNull(b2);

        Assertions.assertTrue(detect(b1, b2) > 50.);
    }

    @Test
    public void testNoIntersection() {
        DataSet ds = importOsmFile(new File("test/data/overlapping/not_intersection.osm"), "");
        Assertions.assertNotNull(ds);

        Way b1 = ds.getWays().stream().filter(w -> w.hasTag("name", "1")).findFirst().orElse(null);
        Way b2 = ds.getWays().stream().filter(w -> w.hasTag("name", "2")).findFirst().orElse(null);
        Assertions.assertNotNull(b1);
        Assertions.assertNotNull(b2);

        Assertions.assertEquals(0., detect(b1, b2), 0.1);
    }

    @Test
    public void testCrossOverlappingLess10percent() {
        DataSet ds = importOsmFile(new File("test/data/overlapping/crossing_less_10.osm"), "");
        Assertions.assertNotNull(ds);

        Way b1 = ds.getWays().stream().filter(w -> w.hasTag("name", "1")).findFirst().orElse(null);
        Way b2 = ds.getWays().stream().filter(w -> w.hasTag("name", "2")).findFirst().orElse(null);
        Assertions.assertNotNull(b1);
        Assertions.assertNotNull(b2);

        Assertions.assertTrue(detect(b1, b2) < 10.);
    }

    @Test
    public void testCrossOverlappingOver90percent() {
        DataSet ds = importOsmFile(new File("test/data/overlapping/crossing_over_90.osm"), "");
        Assertions.assertNotNull(ds);

        Way b1 = ds.getWays().stream().filter(w -> w.hasTag("name", "1")).findFirst().orElse(null);
        Way b2 = ds.getWays().stream().filter(w -> w.hasTag("name", "2")).findFirst().orElse(null);
        Assertions.assertNotNull(b1);
        Assertions.assertNotNull(b2);

        Assertions.assertTrue(detect(b1, b2) > 90.);
    }

    @Test
    public void testCrossOverlapping100percent() {
        DataSet ds = importOsmFile(new File("test/data/overlapping/same_coordinates.osm"), "");
        Assertions.assertNotNull(ds);

        Way b1 = ds.getWays().stream().filter(w -> w.hasTag("name", "1")).findFirst().orElse(null);
        Way b2 = ds.getWays().stream().filter(w -> w.hasTag("name", "2")).findFirst().orElse(null);
        Assertions.assertNotNull(b1);
        Assertions.assertNotNull(b2);

        Assertions.assertEquals(100.0, detect(b1, b2), 1);
    }

    @Test
    public void testUnclosedBuildingIsSkipped() {
        // An unfinished building outline with a building tag is not an area – it must not fail the
        // import, it is simply skipped by the overlap detection.
        Way openWay = new Way();
        openWay.addNode(new Node(new LatLon(0, 0)));
        openWay.addNode(new Node(new LatLon(1, 1)));
        openWay.addNode(new Node(new LatLon(0, 2)));

        Way closedWay = new Way();
        closedWay.addNode(new Node(new LatLon(5, 5)));
        closedWay.addNode(new Node(new LatLon(6, 5)));
        closedWay.addNode(new Node(new LatLon(6, 6)));
        closedWay.addNode(new Node(new LatLon(5, 5)));

        Assertions.assertEquals(0.0, detect(openWay, closedWay), 0.001);
        Assertions.assertEquals(0.0, detect(closedWay, openWay), 0.001);
    }
}
