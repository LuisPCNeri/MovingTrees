@FilterDef(
        name = MunicipalityFilter.NAME,
        parameters = @ParamDef(name = MunicipalityFilter.PARAMETER, type = Long.class),
        applyToLoadByKey = true)
package pt.ua.MovingTree.entities;

import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
import pt.ua.MovingTree.security.MunicipalityFilter;
