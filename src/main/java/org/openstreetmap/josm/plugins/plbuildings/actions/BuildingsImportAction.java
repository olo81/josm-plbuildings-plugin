package org.openstreetmap.josm.plugins.plbuildings.actions;

import static org.openstreetmap.josm.plugins.plbuildings.utils.PostCheckUtils.findLifecyclePrefixBuildingTags;
import static org.openstreetmap.josm.plugins.plbuildings.utils.PostCheckUtils.findUncommonTags;
import static org.openstreetmap.josm.tools.I18n.tr;

import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import javax.swing.SwingUtilities;
import org.openstreetmap.josm.actions.JosmAction;
import org.openstreetmap.josm.data.Bounds;
import org.openstreetmap.josm.data.coor.LatLon;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.data.osm.OsmPrimitive;
import org.openstreetmap.josm.data.osm.OsmPrimitiveType;
import org.openstreetmap.josm.data.osm.TagMap;
import org.openstreetmap.josm.data.osm.Way;
import org.openstreetmap.josm.gui.MainApplication;
import org.openstreetmap.josm.gui.MapFrame;
import org.openstreetmap.josm.plugins.plbuildings.BuildingsImportManager;
import org.openstreetmap.josm.plugins.plbuildings.BuildingsPlugin;
import org.openstreetmap.josm.plugins.plbuildings.BuildingsSettings;
import org.openstreetmap.josm.plugins.plbuildings.actions.importstrategy.FullImportStrategy;
import org.openstreetmap.josm.plugins.plbuildings.actions.importstrategy.GeometryUpdateStrategy;
import org.openstreetmap.josm.plugins.plbuildings.actions.importstrategy.ImportStrategy;
import org.openstreetmap.josm.plugins.plbuildings.actions.importstrategy.TagsUpdateStrategy;
import org.openstreetmap.josm.plugins.plbuildings.enums.ImportStatus;
import org.openstreetmap.josm.plugins.plbuildings.exceptions.ImportActionCanceledException;
import org.openstreetmap.josm.plugins.plbuildings.gui.LifecyclePrefixBuildingTagDialog;
import org.openstreetmap.josm.plugins.plbuildings.gui.PlBuildingsConflictResolverDialog;
import org.openstreetmap.josm.plugins.plbuildings.gui.UncommonTagDialog;
import org.openstreetmap.josm.plugins.plbuildings.models.BuildingsImportData;
import org.openstreetmap.josm.plugins.plbuildings.models.BuildingsImportStats;
import org.openstreetmap.josm.tools.ImageProvider;
import org.openstreetmap.josm.tools.Logging;
import org.openstreetmap.josm.tools.Shortcut;

public class BuildingsImportAction extends JosmAction {
    static final String DESCRIPTION = tr(
        "Import the building at the location pointed to by the cursor and/or replace/update the selected one."
    );
    static final String TITLE = "PlBuildings: " + tr("Download building");
    static final BuildingsImportStats importStats = BuildingsImportStats.getInstance();

    /**
     * Guards against a second import started while the first one is still downloading/importing.
     * The flag is reset when the download task finishes.
     */
    private static final AtomicBoolean importRunning = new AtomicBoolean(false);

    public static boolean isImportRunning() {
        return importRunning.get();
    }

    public static void setImportRunning(boolean running) {
        importRunning.set(running);
    }

    public BuildingsImportAction() {
        super(
            TITLE,
            (ImageProvider) null,
            DESCRIPTION,
            Shortcut.registerShortcut(
                BuildingsPlugin.info.name + ":download:building",
                TITLE,
                KeyEvent.VK_1,
                Shortcut.CTRL_SHIFT
            ),
            false,
            BuildingsPlugin.info.name + ":buildings_import",
            false
        );
    }

    public static LatLon getCurrentCursorLocation() {
        try {
            Point mousePosition = MouseInfo.getPointerInfo().getLocation();
            // Use SwingUtilties conversion to handle scaling bug on macOS Sequoia 15
            SwingUtilities.convertPointFromScreen(mousePosition, MainApplication.getMap().mapView);
            return MainApplication.getMap().mapView.getLatLon(mousePosition.getX(), mousePosition.getY());
        } catch (NullPointerException exception) {
            return null;
        }
    }

    /**
     * @return – selected way in give dataset or null
     */
    public static Way getSelectedWay(DataSet ds) {
        Collection<OsmPrimitive> selected = ds.getSelected()
            .stream()
            .filter(osmPrimitive -> osmPrimitive.getType() == OsmPrimitiveType.WAY)
            .collect(Collectors.toList());
        return selected.size() == 1 ? (Way) selected.toArray()[0] : null;
    }

    /**
     * @return – all selected ways in the given dataset (possibly empty)
     */
    public static List<Way> getSelectedWays(DataSet ds) {
        return ds.getSelected()
            .stream()
            .filter(osmPrimitive -> osmPrimitive.getType() == OsmPrimitiveType.WAY)
            .map(Way.class::cast)
            .collect(Collectors.toList());
    }

    public static Bounds getUserFrameViewBounds() {
        MapFrame mapFrame = MainApplication.getMap();
        if (mapFrame == null) { // tests
            return null;

        }
        return mapFrame.mapView.getState().getViewArea().getLatLonBoundsBox();
    }

    public static boolean showDialogIfFoundUncommonTags(Way resultBuilding, BuildingsImportManager manager) {
        if (resultBuilding == null) {
            return false;
        }

        TagMap uncommon = findUncommonTags(resultBuilding);
        if (uncommon.isEmpty()) {
            return false;
        }

        Logging.debug("Found uncommon tags {0}", uncommon);
        manager.setStatus(ImportStatus.ACTION_REQUIRED, null);
        UncommonTagDialog.show(uncommon.getTags().toString().replace("[", "").replace("]", ""));
        return true;
    }

    public static void showDialogIfFoundLifecycleBuildingPrefixedTags(
        Way resultBuilding, BuildingsImportManager manager
    ) {
        if (resultBuilding == null) {
            return;
        }

        TagMap lifecyclePrefixBuildingTags = findLifecyclePrefixBuildingTags(resultBuilding);
        if (lifecyclePrefixBuildingTags.isEmpty()) {
            return;
        }

        Logging.debug("Found tags with life cycle prefixes {0}", lifecyclePrefixBuildingTags);
        manager.setStatus(ImportStatus.ACTION_REQUIRED, null);
        LifecyclePrefixBuildingTagDialog.show(
            lifecyclePrefixBuildingTags.getTags().toString().replace("[", "").replace("]", "")
        );
    }

    public static void performBuildingImport(BuildingsImportManager manager) {
        importStats.addTotalImportActionCounter(1);

        // The download takes a while – the layer may have been switched/removed and the selected
        // building changed or deleted in the meantime. Never modify such stale state.
        DataSet editLayer = manager.getEditLayer();
        if (MainApplication.getMap() != null
            && MainApplication.getLayerManager().getEditDataSet() != editLayer) {
            Logging.info("Building import skipped: the edit layer changed during the download.");
            manager.setStatus(ImportStatus.IMPORT_ERROR, tr("The data layer was changed during the download."));
            return;
        }
        for (Way selectedWay : manager.getSelectedBuildings()) {
            if (selectedWay.getDataSet() == null || selectedWay.isDeleted()) {
                Logging.info("Building import skipped: the selected building changed during the download.");
                manager.setStatus(
                    ImportStatus.IMPORT_ERROR,
                    tr("The selected building was changed or deleted during the download.")
                );
                return;
            }
        }

        BuildingsImportData buildingsImportData = manager.getImportedData();
        if (buildingsImportData == null) {  // Some error at importing data
            return;
        }

        if (buildingsImportData.isOutOfUserFrameView(getUserFrameViewBounds())) {
            Logging.warn("Imported building data outside the user's view.");
            manager.setStatus(ImportStatus.IMPORT_ERROR, tr("Imported building data outside the user's view."));
            return;
        }

        Way importedBuilding = (Way) manager.getNearestImportedBuilding(
            buildingsImportData,
            manager.getCurrentProfile(),
            manager.getCursorLatLon()
        );
        if (importedBuilding == null) {
            Logging.info("Building not found.");
            manager.setStatus(ImportStatus.NO_DATA, tr("Building not found."));
            return;
        }
        // Add importedBuilding to DataSet to prevent DataIntegrityError (primitives without osm metadata)
        new DataSet().addPrimitiveRecursive(importedBuilding);

        ImportStrategy importStrategy;
        switch (BuildingsSettings.IMPORT_MODE.get()) {
            case FULL:
                importStrategy = new FullImportStrategy(manager, importStats, importedBuilding);
                break;
            case GEOMETRY:
                importStrategy = new GeometryUpdateStrategy(manager, importStats, importedBuilding);
                break;
            case TAGS:
                importStrategy = new TagsUpdateStrategy(manager, importStats, importedBuilding);
                break;
            default:
                Logging.error("Incorrect import mode: " + BuildingsSettings.IMPORT_MODE.get());
                manager.setStatus(ImportStatus.IMPORT_ERROR, tr("Incorrect import mode."));
                return;
        }

        try {
            Way resultBuilding = importStrategy.performImport();
            manager.setResultBuilding(resultBuilding);

            boolean hasUncommonTags = BuildingsSettings.UNCOMMON_TAGS_CHECK.get()
                && showDialogIfFoundUncommonTags(resultBuilding, manager);
            showDialogIfFoundLifecycleBuildingPrefixedTags(resultBuilding, manager);
            manager.setStatus(ImportStatus.DONE, null);
            manager.updateGuiTags(hasUncommonTags);
        } catch (ImportActionCanceledException exception) {
            Logging.info("{0} {1}", exception.getStatus(), exception.getMessage());
            manager.setStatus(exception.getStatus(), exception.getMessage());
        } catch (RuntimeException exception) {
            // Any unexpected error must be shown to the user – otherwise the click would silently
            // do nothing (the geometry would simply not appear).
            Logging.error("PlBuildings runtime error at building import: {0}", exception);
            manager.setStatus(
                ImportStatus.IMPORT_ERROR,
                tr("Cannot import the building ({0}).", BuildingsImportManager.describeError(exception))
            );
        } finally {
            manager.getEditLayer().clearSelection();
            importStats.save();
        }
    }

    @Override
    public void actionPerformed(ActionEvent actionEvent) {
        if (PlBuildingsConflictResolverDialog.isConflictDialogOpen()) {
            // Never start a second import while the user is resolving a tag conflict – it would
            // stack a second conflict dialog on top of the first one.
            Logging.info("PlBuildings import skipped: a tag conflict dialog is already open.");
            return;
        }
        if (!importRunning.compareAndSet(false, true)) {
            // The user clicked again while the previous import is still downloading/importing.
            Logging.info("PlBuildings import skipped: another import is already running.");
            return;
        }
        DataSet currentDataSet = getLayerManager().getEditDataSet();
        if (currentDataSet == null) {
            Logging.info("PlBuildings import skipped: no editable data layer.");
            return;
        }

        // Get selection first – it must be got before starting downloading
        // to avoid changing incorrect building in future – which is possible if user importing so fast and
        // downloading takes longer then selecting next building to update
        List<Way> selectedBuildings = getSelectedWays(currentDataSet).stream()
            .filter(way -> way.hasKey("building"))
            .collect(Collectors.toList());
        LatLon cursorLatLon = getCurrentCursorLocation();

        BuildingsImportManager buildingsImportManager = BuildingsImportManager.createWithSelectedBuildings(
            currentDataSet,
            cursorLatLon,
            selectedBuildings
        );
        try {
            buildingsImportManager.validate();
        } catch (ImportActionCanceledException exception) {
            Logging.info("{0} {1}", exception.getStatus(), exception.getMessage());
            buildingsImportManager.setStatus(exception.getStatus(), exception.getMessage());
            setImportRunning(false);
            return;
        }

        buildingsImportManager.run();
    }
}