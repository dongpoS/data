package sap.coe.networkspendmgt.services.impl;

import com.google.common.collect.Lists;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.util.CollectionUtils;
import sap.coe.networkspendmgt.facade.common.CommonOptionFacade;
import sap.coe.networkspendmgt.helper.SQLHelper;
import sap.coe.networkspendmgt.next.dto.CommonOptionDto;
import sap.coe.networkspendmgt.next.dto.PagingSorting;
import sap.coe.networkspendmgt.next.dto.SearchPageData;
import sap.coe.networkspendmgt.services.BaseSearchService;
import sap.coe.networkspendmgt.services.PerformanceEvaluationFormulasService;
import sap.coe.networkspendmgt.services.model.PerformanceEvaluationFormulas;

import java.util.List;
import java.util.Map;

@Repository
public class PerformanceEvaluationFormulasServiceImpl extends BaseServiceImpl<PerformanceEvaluationFormulas>
        implements PerformanceEvaluationFormulasService {

    @Autowired
    private CommonOptionFacade commonOptionFacade;
    @Autowired
    private BaseSearchService baseSearchService;

    @Override
    public SearchPageData<Map> search(Map<String, Object> params) {
        // @formatter:off
        String sql =
                "SELECT "+
                        "pi.ID AS indicatorId, " +
                        "pi.NAME , " +
                        "pi.DIMENSION, " +
                        "pi.TYPE, " +
                        "pi.DESCRIPTION, " +
                        "pef.ID AS formulasId, " +
                        "pef.FORMULAS " +
                        "FROM " +
                        "PERF_INDICATOR pi " +
                        "LEFT JOIN PERF_EVALUATION_FORMULAS pef ON pi.ID = pef.INDICATORID " +
                        "WHERE pi.ISDEL != 'Y' and pi.TYPE='Quantitative' ";//定量指标 - 只需要
        // @formatter:on
        // conditions
        StringBuilder sqlBuilder = new StringBuilder(sql);
        SQLHelper.appendEqualIfExisted("AND pi.DIMENSION = :dimension ", params.get("dimension"), sqlBuilder);
        SQLHelper.appendEqualIfExisted("AND pef.ID = :formulasId ", params.get("formulasId"), sqlBuilder);
        SQLHelper.appendEqualIfExisted("AND pi.ID = :indicatorId ", params.get("indicatorId"), sqlBuilder);

        SQLHelper.populateLikeIfExisted("AND pi.NAME LIKE :name ", "name", sqlBuilder, params);

        SearchPageData<Map> result = baseSearchService.queryPageData(sqlBuilder.toString(), params, PagingSorting.fromParams(params), Map.class);

        if (!CollectionUtils.isEmpty(result.getData())) {
            List<CommonOptionDto> dimensions = commonOptionFacade.getOptions(CommonOptionFacade.AvailableOptionConfigCode.perf_dimension.name(), Lists.newArrayList());
            result.getData().stream().forEach(itm -> {
                dimensions.stream().filter(d -> itm.get("DIMENSION").equals(d.getCode())).findFirst().ifPresent(d -> itm.put("DIMENSIONNAME", d.getName()));
            });
        }
        return result;
    }
}
