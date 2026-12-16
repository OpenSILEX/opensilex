//******************************************************************************
//                          GeneticResourceMetadataModel.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.dal;

import org.opensilex.nosql.mongodb.metadata.MetaDataModel;

import java.net.URI;
import java.util.List;
import java.util.Map;

/**
 * Attributes of a genetic resource, stored in MongoDB.
 * <p>
 * Same documents as the germplasm attributes (same collection, same fields): the attributes entered with one
 * service are seen by the other. Visibility (public, groups) is copied from the resource, to filter the attribute
 * keys a user can see.
 */
public class GeneticResourceMetadataModel extends MetaDataModel {

    public static final String IS_PUBLIC_FIELD = "isPublic";
    private Boolean isPublic;

    public static final String GROUPS_FIELD = "groups";
    private List<URI> groups;

    public GeneticResourceMetadataModel() {
        super();
    }

    public GeneticResourceMetadataModel(Map<String, String> attributes) {
        super(attributes);
    }

    public Boolean getIsPublic() {
        return isPublic;
    }

    public void setIsPublic(Boolean isPublic) {
        this.isPublic = isPublic;
    }

    public List<URI> getGroups() {
        return groups;
    }

    public void setGroups(List<URI> groups) {
        this.groups = groups;
    }
}
