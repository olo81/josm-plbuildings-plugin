package org.openstreetmap.josm.plugins.plbuildings.commands;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.openstreetmap.josm.command.ChangeNodesCommand;
import org.openstreetmap.josm.command.Command;
import org.openstreetmap.josm.command.MoveCommand;
import org.openstreetmap.josm.data.coor.LatLon;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.OsmPrimitive;
import org.openstreetmap.josm.data.osm.Way;

/**
 * Moves the attached nodes (e.g. doors) onto the closest points of the new building outline and
 * inserts them into the outline, so they stay attached to the building instead of being orphaned
 * by the deletion of the old parts. The building is resolved lazily at execution time because it
 * is created by the preceding command of the sequence.
 */
public final class AttachNodesToBuildingCommand extends Command {
    private final CommandResultBuilding resultBuilding;
    private final List<Node> nodesToAttach;
    private final List<Command> executedCommands = new ArrayList<>();

    public AttachNodesToBuildingCommand(
        DataSet dataSet, CommandResultBuilding resultBuilding, List<Node> nodesToAttach
    ) {
        super(dataSet);
        this.resultBuilding = resultBuilding;
        this.nodesToAttach = nodesToAttach;
    }

    @Override
    public boolean executeCommand() {
        Way building = resultBuilding.getResultBuilding();
        Map<Node, LatLon> projections = new HashMap<>();
        for (Node node : nodesToAttach) {
            projections.put(node, ReplaceBuildingGeometryCommand.closestPointOnWay(node.getCoor(), building));
        }
        for (Node node : nodesToAttach) {
            MoveCommand moveCommand = new MoveCommand(node, projections.get(node));
            moveCommand.executeCommand();
            executedCommands.add(moveCommand);
        }
        ChangeNodesCommand insertNodesCommand = new ChangeNodesCommand(
            building, ReplaceBuildingGeometryCommand.insertStickyNodes(building, nodesToAttach)
        );
        insertNodesCommand.executeCommand();
        executedCommands.add(insertNodesCommand);
        return true;
    }

    @Override
    public void fillModifiedData(
        Collection<OsmPrimitive> modified,
        Collection<OsmPrimitive> deleted,
        Collection<OsmPrimitive> added
    ) {
        modified.addAll(nodesToAttach);
        Way building = resultBuilding.getResultBuilding();
        if (building != null) {
            modified.add(building);
        }
    }

    @Override
    public void undoCommand() {
        for (int i = executedCommands.size() - 1; i >= 0; i--) {
            executedCommands.get(i).undoCommand();
        }
        executedCommands.clear();
    }

    @Override
    public String getDescriptionText() {
        return tr("Attached the doors to the building");
    }
}
