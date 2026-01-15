package sap.coe.networkspendmgt.services.impl;

import org.springframework.stereotype.Repository;
import sap.coe.networkspendmgt.services.PerformanceIndicatorService;
import sap.coe.networkspendmgt.services.model.PerformanceIndicator;

@Repository
public class PerformanceIndicatorServiceImpl extends BaseServiceImpl<PerformanceIndicator> implements PerformanceIndicatorService {

    /**
     * @see sap.coe.networkspendmgt.services.query.ConditionBuilder
     */
    private static final String[] FIELDS_FILTERING = new String[]{"%name", "dimension", "type", "isDel"};

    @Override
    public String[] getFilteringFields() {
        return FIELDS_FILTERING;
    }

    @Override
    public String generateIndicatorCode(String dimension) {
        int count = getCount("DIMENSION = ?", dimension);
        String countStr = String.valueOf(count+1);
        StringBuilder code = new StringBuilder(dimension);
        for(int i=0; i<4-countStr.length(); i++) {
            code.append("0");
        }
        code.append(countStr);
        return code.toString();
    }

}
