//******************************************************************************
//                           PhisWsModule.java
// OpenSILEX
//******************************************************************************
package org.opensilex.yvonx;

import org.opensilex.OpenSilexModule;
import org.opensilex.server.extensions.APIExtension;
import org.opensilex.sparql.extensions.SPARQLExtension;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Yvonx opensilex module implementation
 */
public class YvonxModule extends OpenSilexModule implements APIExtension, SPARQLExtension {
    
    private final static Logger LOGGER = LoggerFactory.getLogger(YvonxModule.class);
}
