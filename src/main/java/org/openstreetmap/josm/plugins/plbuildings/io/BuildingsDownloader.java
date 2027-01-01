package org.openstreetmap.josm.plugins.plbuildings.io;

import static org.openstreetmap.josm.plugins.plbuildings.utils.JsonUtil.provider;
import static org.openstreetmap.josm.tools.I18n.tr;

import jakarta.json.JsonArray;
import jakarta.json.JsonObject;
import jakarta.json.JsonReader;
import jakarta.json.JsonValue;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.openstreetmap.josm.data.coor.LatLon;
import org.openstreetmap.josm.data.osm.DataSet;
import org.openstreetmap.josm.io.GeoJSONReader;
import org.openstreetmap.josm.io.IllegalDataException;
import org.openstreetmap.josm.io.OsmJsonReader;
import org.openstreetmap.josm.plugins.plbuildings.BuildingsImportManager;
import org.openstreetmap.josm.plugins.plbuildings.BuildingsSettings;
import org.openstreetmap.josm.plugins.plbuildings.enums.ImportStatus;
import org.openstreetmap.josm.plugins.plbuildings.models.BuildingsImportData;
import org.openstreetmap.josm.plugins.plbuildings.models.DataSourceConfig;
import org.openstreetmap.josm.plugins.plbuildings.models.DataSourceProfile;
import org.openstreetmap.josm.tools.Http1Client;
import org.openstreetmap.josm.tools.HttpClient;
import org.openstreetmap.josm.tools.Logging;

public class BuildingsDownloader {
    /**
     * Download buildings from PLBuildings Server API and parse it as DataSets. It also updates the status on any error.
     *
     * @param manager ImportManager which contains DataSourceConfig for current download.
     * @return BuildingsImportData with downloaded data or empty datasets or null if IO/parse error
     */
    public static BuildingsImportData getBuildingsImportData(BuildingsImportManager manager) {
        String url = buildUrl(manager.getDataSourceConfig(), manager.getCursorLatLon(), manager.getCurrentProfile());
        try {
            InputStream responseStream = download(url);
            return parseData(responseStream);
        } catch (IOException ioException) {
            Logging.warn("Connection error with getting building data: {0}", ioException.getMessage());
            manager.setStatus(
                ImportStatus.CONNECTION_ERROR,
                tr("Cannot download the building data ({0}).", BuildingsImportManager.describeError(ioException))
            );
        } catch (Exception parseAndOtherExceptions) {
            Logging.error("Parsing error – dataset from the server: {0}", parseAndOtherExceptions.getMessage());
            manager.setStatus(
                ImportStatus.IMPORT_ERROR,
                tr("Cannot read the downloaded building data ({0}).",
                    BuildingsImportManager.describeError(parseAndOtherExceptions))
            );
        }
        return null;
    }

    /**
     * @param latLon location of searching building (EPSG 4326)
     */
    public static String buildUrl(DataSourceConfig dataSourceConfig, LatLon latLon, DataSourceProfile currentProfile) {
        String serverBaseApiUrl = dataSourceConfig.getServerByName(currentProfile.getDataSourceServerName()).getUrl();

        String dataSourceQueryParam = currentProfile.getGeometry();
        if (!currentProfile.getGeometry().equals(currentProfile.getTags())) {
            dataSourceQueryParam += "," + currentProfile.getTags();
        }

        return String.format(
            Locale.US,
            "%s%s/?lat=%f&lon=%f&data_sources=%s",
            serverBaseApiUrl, DownloaderConstants.API_BUILDING_AT, latLon.lat(), latLon.lon(), dataSourceQueryParam
        );
    }

    /**
     * @param serverUrl full url to make request (with params etc.)
     */
    static InputStream download(String serverUrl) throws IOException {
        Logging.info("Getting buildings data from: {0}", serverUrl);

        URL url = new URL(serverUrl);
        HttpClient httpClient = new Http1Client(url, "GET");
        httpClient.setConnectTimeout(BuildingsSettings.CONNECTION_TIMEOUT.get());
        httpClient.setHeader("User-Agent", DownloaderConstants.USER_AGENT);
        httpClient.connect();
        HttpClient.Response response = httpClient.getResponse();
        if (response.getResponseCode() != HttpURLConnection.HTTP_OK) {
            // Without this a server error (e.g. HTTP 500) would look like a data parsing error.
            throw new IOException("Server returned HTTP " + response.getResponseCode());
        }

        return response.getContent();
    }

    static BuildingsImportData parseData(InputStream responseStream) throws IllegalDataException {
        BuildingsImportData dataSourceBuildingsData = new BuildingsImportData();

        JsonReader reader = provider.createReader(responseStream);
        JsonArray dataSourcesObjectsData = reader.readArray();
        for (JsonValue jsonValue : dataSourcesObjectsData) {
            JsonObject dataSourceObject = jsonValue.asJsonObject();

            String source = dataSourceObject.getString("source");
            String format = dataSourceObject.getString("format");
            if (dataSourceObject.isNull("data")) {
                dataSourceBuildingsData.add(source, new DataSet());
                continue;
            }
            String data = dataSourceObject.getJsonObject("data").toString();

            if (format.equals("geojson")) {
                dataSourceBuildingsData.add(
                    source, GeoJSONReader.parseDataSet(
                        new ByteArrayInputStream(data.getBytes(StandardCharsets.UTF_8)), null
                    )
                );
            } else if (format.equals("osmjson")) {
                dataSourceBuildingsData.add(
                    source, OsmJsonReader.parseDataSet(
                        new ByteArrayInputStream(data.getBytes(StandardCharsets.UTF_8)), null
                    )
                );
            } else {
                Logging.warn("Error at parsing buildings data: Unsupported data format! ({0})", format);
            }
        }
        reader.close();
        return dataSourceBuildingsData;
    }
}
