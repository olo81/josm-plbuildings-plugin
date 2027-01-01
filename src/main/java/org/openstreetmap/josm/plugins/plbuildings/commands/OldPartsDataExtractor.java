package org.openstreetmap.josm.plugins.plbuildings.commands;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.openstreetmap.josm.command.AddCommand;
import org.openstreetmap.josm.command.Command;
import org.openstreetmap.josm.data.coor.LatLon;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.Way;
import org.openstreetmap.josm.plugins.plbuildings.data.BuildingsTags;
import org.openstreetmap.josm.tools.Logging;

/**
 * Extracts the addresses and the services of the old building parts as separate nodes placed at the
 * part centres. A single service shares the node with the part's address (a shop with its address is
 * one point); multiple services get one node each.
 */
public final class OldPartsDataExtractor {
    private OldPartsDataExtractor() {
    }

    /**
     * @return the commands which create the extracted address and service nodes
     */
    public static List<Command> createAddressAndServiceNodesCommands(DataSet dataSet, List<Way> oldBuildings) {
        List<Command> commands = new ArrayList<>();
        for (Way oldBuilding : oldBuildings) {
            Map<String, String> addressTags = new LinkedHashMap<>();
            Map<String, String> serviceTags = new LinkedHashMap<>();
            for (Map.Entry<String, String> tag : oldBuilding.getKeys().entrySet()) {
                if (tag.getKey().startsWith("addr:")) {
                    addressTags.put(tag.getKey(), tag.getValue());
                } else if (BuildingsTags.SERVICE_TAGS.contains(tag.getKey())) {
                    serviceTags.put(tag.getKey(), tag.getValue());
                }
            }
            if (addressTags.isEmpty() && serviceTags.isEmpty()) {
                continue;
            }
            LatLon center = oldBuilding.getBBox().getCenter();
            boolean singleService = serviceTags.size() == 1;

            if (!addressTags.isEmpty()) {
                Node addressNode = new Node(center);
                addressTags.forEach(addressNode::put);
                if (singleService) {
                    serviceTags.forEach(addressNode::put);
                    String name = oldBuilding.get("name");
                    if (name != null) {
                        addressNode.put("name", name);
                    }
                }
                commands.add(new AddCommand(dataSet, addressNode));
                Logging.info("Extracted address node for {0}", addressTags);
            }
            if (singleService && addressTags.isEmpty()) {
                Node serviceNode = new Node(center);
                serviceTags.forEach(serviceNode::put);
                String name = oldBuilding.get("name");
                if (name != null) {
                    serviceNode.put("name", name);
                }
                commands.add(new AddCommand(dataSet, serviceNode));
                Logging.info("Extracted service node for {0}", serviceTags);
            } else if (!singleService) {
                for (Map.Entry<String, String> service : serviceTags.entrySet()) {
                    Node serviceNode = new Node(center);
                    serviceNode.put(service.getKey(), service.getValue());
                    commands.add(new AddCommand(dataSet, serviceNode));
                    Logging.info("Extracted service node for {0}={1}", service.getKey(), service.getValue());
                }
            }
        }
        return commands;
    }
}
