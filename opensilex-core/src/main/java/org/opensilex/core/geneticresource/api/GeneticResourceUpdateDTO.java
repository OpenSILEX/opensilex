//******************************************************************************
//                          GeneticResourceUpdateDTO.java
// OpenSILEX - Licence AGPL V3.0 - https://www.gnu.org/licenses/agpl-3.0.en.html
// Copyright © INRAE 2026.
//******************************************************************************
package org.opensilex.core.geneticresource.api;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;

import javax.validation.constraints.NotNull;

/**
 * @author efernandez
 * A genetic resource to update.
 */
@ApiModel
public class GeneticResourceUpdateDTO extends GeneticResourceCreationDTO {

    @NotNull
    @ApiModelProperty(value = "URI of the resource to update", required = true,
            example = "http://opensilex.test/id/germplasm/strain.k-12")
    @Override
    public String getUri() {
        return uri;
    }
}
