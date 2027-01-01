package org.openstreetmap.josm.plugins.plbuildings.commands;

import static org.openstreetmap.josm.tools.I18n.tr;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.openstreetmap.josm.command.Command;
import org.openstreetmap.josm.command.DeleteCommand;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.Node;
import org.openstreetmap.josm.data.osm.OsmPrimitive;
import org.openstreetmap.josm.data.osm.Way;

/**
 * Deletes the old parts and the untagged nodes which were used only by them. The deletion set is
 * computed at execution time (not at construction time), because the preceding commands of the
 * sequence may reuse some of the old nodes in the new building outline (the new building is
 * snapped to existing nodes) – such nodes must stay in the dataset, otherwise the new building
 * would reference a deleted node and the upload would fail with a data integrity error.
 */
public final class DeleteOldPartsCommand extends Command {
    private final List<Way> oldBuildings;
    private DeleteCommand deleteCommand;

    public DeleteOldPartsCommand(DataSet dataSet, List<Way> oldBuildings) {
        super(dataSet);
        this.oldBuildings = oldBuildings;
    }

    @Override
    public boolean executeCommand() {
        Set<OsmPrimitive> primitivesToDelete = new LinkedHashSet<>(oldBuildings);
        for (Way oldBuilding : oldBuildings) {
            for (Node node : oldBuilding.getNodes()) {
                if (node.isTagged()) {
                    continue; // tagged nodes (e.g. doors) are kept and were already attached
                }
                boolean referencedElsewhere = node.getReferrers().stream()
                    .anyMatch(referrer -> !oldBuildings.contains(referrer));
                if (!referencedElsewhere) {
                    primitivesToDelete.add(node);
                }
            }
        }
        deleteCommand = new DeleteCommand(getAffectedDataSet(), primitivesToDelete);
        return deleteCommand.executeCommand();
    }

    @Override
    public void undoCommand() {
        if (deleteCommand != null) {
            deleteCommand.undoCommand();
        }
    }

    @Override
    public void fillModifiedData(
        Collection<OsmPrimitive> modified,
        Collection<OsmPrimitive> deleted,
        Collection<OsmPrimitive> added
    ) {
        if (deleteCommand != null) {
            deleteCommand.fillModifiedData(modified, deleted, added);
        }
    }

    @Override
    public Collection<? extends OsmPrimitive> getParticipatingPrimitives() {
        return deleteCommand != null ? deleteCommand.getParticipatingPrimitives() : oldBuildings;
    }

    @Override
    public String getDescriptionText() {
        return tr("Delete old parts");
    }
}
