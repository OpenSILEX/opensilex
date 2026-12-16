//******************************************************************************
//                          GeneticResourceMetadataDAO.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.dal;

import com.mongodb.client.model.Filters;
import org.bson.Document;
import org.opensilex.nosql.mongodb.metadata.MetaDataDaoV2;
import org.opensilex.nosql.mongodb.service.v2.MongoDBServiceV2;
import org.opensilex.security.account.dal.AccountModel;
import org.opensilex.security.group.dal.GroupModel;
import org.opensilex.sparql.model.SPARQLResourceModel;

import java.util.List;
import java.util.Set;

/**
 * Attributes of genetic resources in MongoDB (collection shared with the germplasms).
 */
public class GeneticResourceMetadataDAO extends MetaDataDaoV2<GeneticResourceMetadataModel> {

    public GeneticResourceMetadataDAO(MongoDBServiceV2 mongodb, String collectionName) {
        super(mongodb, GeneticResourceMetadataModel.class, collectionName);
    }

    /**
     * @return the attribute keys of the resources the user can see (public, published by the user or in one of its groups)
     */
    public Set<String> getDistinctKeys(AccountModel account, List<GroupModel> groups) {
        if (account.isAdmin()) {
            return getDistinctKeys(null);
        }
        var filter = Filters.or(
                new Document(GeneticResourceMetadataModel.IS_PUBLIC_FIELD, true),
                new Document(GeneticResourceMetadataModel.PUBLISHER_FIELD, account.getUri()),
                Filters.in(
                        GeneticResourceMetadataModel.GROUPS_FIELD,
                        groups.stream().map(SPARQLResourceModel::getUri).toList()
                )
        );
        return getDistinctKeys(filter);
    }
}
