package sap.coe.networkspendmgt.services.impl;

import org.springframework.stereotype.Repository;
import sap.coe.networkspendmgt.next.dto.CustomSqlQueryReq;
import sap.coe.networkspendmgt.next.dto.PagingSorting;
import sap.coe.networkspendmgt.next.dto.SearchPageData;
import sap.coe.networkspendmgt.services.BaseSearchService;
import sap.coe.networkspendmgt.services.PerformanceRatingStatusQService;
import sap.coe.networkspendmgt.services.model.PerformanceRatingStatusD;
import sap.coe.networkspendmgt.services.model.PerformanceRatingStatusQ;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
public class PerformanceRatingStatusQServiceImpl extends BaseServiceImpl<PerformanceRatingStatusQ> implements PerformanceRatingStatusQService {


    @Resource
    private BaseSearchService baseSearchService;

    @Override
    public SearchPageData<PerformanceRatingStatusQ> getListTco(String id) {
        CustomSqlQueryReq req = this.searchTCO(id);
        PagingSorting pg = new PagingSorting();
        pg.setPage(1);
        pg.setPageSize(6);
        return baseSearchService.queryPageData(req.getSql(), req.getParam(), pg, PerformanceRatingStatusQ.class);
    }


    private CustomSqlQueryReq searchTCO(String id) {
        StringBuffer sql = new StringBuffer(
                "SELECT  * FROM PERF_RATING_STATUS_C \n" +
                        "prc\n" +
                        "WHERE 1 = 1 "
        );
        Map<String, Object> attributes = new HashMap<>();
        if (null != id) {
            sql.append(" AND prc.MANUFACTURERID  = ").append(id);
        }
        sql.append("   ORDER BY prc.CREATED_ON  DESC ");
        return CustomSqlQueryReq.builder().sql(sql.toString()).param(attributes).build();
    }

}
