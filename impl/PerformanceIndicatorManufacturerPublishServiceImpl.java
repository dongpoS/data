package sap.coe.networkspendmgt.services.impl;

import org.springframework.stereotype.Repository;
import sap.coe.networkspendmgt.services.PerformanceIndicatorManufacturerPublishService;
import sap.coe.networkspendmgt.services.model.PerformanceIndicatorManufacturerPTask;
@Repository
public class PerformanceIndicatorManufacturerPublishServiceImpl extends BaseServiceImpl<PerformanceIndicatorManufacturerPTask> implements PerformanceIndicatorManufacturerPublishService {

    @Override
    public void updatePublished(String manufacturerId, String manufacturerType, String belongUerId, Integer year, Integer month) {
        String sql = "UPDATE PERF_INDICATOR_THRESHOLD_PUBLISH_TASK SET STATUSPUBLISH = 'Y' WHERE MANUFACTURERID = ? AND MANUFACTURERTYPE = ? AND BELONGUERID = ? AND \"YEAR\" = ? AND \"MONTH\" = ?";
        getJDBCTemplate().update(sql, manufacturerId, manufacturerType, belongUerId, year, month);
    }
}
