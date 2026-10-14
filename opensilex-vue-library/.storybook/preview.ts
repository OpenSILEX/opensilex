import type { Preview } from "@storybook/vue3-vite";

// Prérequis côté hôte de la librairie (cf. README) ; le thème est celui d'opensilex-front, pour l'affichage uniquement
import "bootstrap/dist/css/bootstrap.min.css";
import "bootstrap-icons/font/bootstrap-icons.css";
import "../../opensilex-front/front/theme/opensilex/variables.css";
import "../../opensilex-front/front/theme/opensilex/main.css";

import { library } from "@fortawesome/fontawesome-svg-core";
import { fas } from "@fortawesome/free-solid-svg-icons";

library.add(fas);
