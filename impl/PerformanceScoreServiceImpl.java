package sap.coe.networkspendmgt.services.impl;

import com.google.common.collect.Maps;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang.StringUtils;
import org.springframework.stereotype.Repository;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;
import sap.coe.networkspendmgt.services.PerformanceIndicatorService;
import sap.coe.networkspendmgt.services.PerformanceIndicatorService.PERF_DIMENSION;
import sap.coe.networkspendmgt.services.PerformanceScoreService;
import sap.coe.networkspendmgt.services.model.PerformanceScore;
import sap.coe.networkspendmgt.util.Arith;
import sap.coe.networkspendmgt.util.DateUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Slf4j
@Repository
public class PerformanceScoreServiceImpl extends BaseServiceImpl<PerformanceScore> implements PerformanceScoreService {

    /**
     * 根据小品类和流程号查询
     *
     * @param manufacturerCode 制造商编号
     * @param code             小品类编号
     * @return
     */
    @Override
    public List<PerformanceScore> getList(String manufacturerCode, String code) {
        StringBuffer sql = new StringBuffer();
        sql.append("SELECT ");
        sql.append("T.ID AS id, T.MANUFACTURERID AS MANUFACTURERID, T.MANUFACTURERTYPE AS MANUFACTURERTYPE, ");
        sql.append("T.CODES AS codes, T.\"YEAR\"  AS \"YEAR\", T.\"MONTH\" AS \"MONTH\", ");
        sql.append(" T.SCORET AS scoreT, T.SCOREQ AS scoreQ, T.SCORED AS scoreD, T.SCOREC AS scoreC ");
        sql.append("FROM PERF_SCORE T ");
        sql.append("LEFT JOIN MANUFACTURER M ON M.ID  = T.MANUFACTURERID ");
        sql.append("LEFT JOIN CATEGORYS S ON S.CODES  = T.CODES ");
        sql.append("WHERE T.MANUFACTURERTYPE  = 'AML' ");

        Map<String, Object> map = Maps.newHashMap();
        if (StringUtils.isNotBlank(manufacturerCode)) {
            sql.append("AND M.CODE = :MCODE ");
            map.put("MCODE", manufacturerCode);
        }

        if (StringUtils.isNotBlank(manufacturerCode)) {
            sql.append("AND T.CODES = :CODES ");
            map.put("CODES", code);
        }

        sql.append("ORDER BY T.CREATED_ON DESC LIMIT 6");

        List<PerformanceScore> list = this.queryData(sql.toString(), map);
        sql.setLength(0);
        return list;
    }

    @Override
    public Map<String, BigDecimal> getDQAverageScore(String manufacturerCode, String codes, int monthWithin, int limit) {

        BigDecimal d = getAverageScore(manufacturerCode, codes, PERF_DIMENSION.D, monthWithin, limit);
        BigDecimal q = getAverageScore(manufacturerCode, codes, PERF_DIMENSION.Q, monthWithin, limit);

        //无绩效（-1） 转化为 0 分
        BigDecimal dFinal = d.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : d;
        BigDecimal qFinal = q.compareTo(BigDecimal.ZERO) < 0 ? BigDecimal.ZERO : q;

        return Map.of(
                PERF_DIMENSION.D, dFinal,
                PERF_DIMENSION.Q, qFinal
        );
    }

    @Override
    public BigDecimal getAverageScore(String manufacturerCode, String codes, String perfDeminstion, int monthWithin, int limit) {

        validate(manufacturerCode, codes, perfDeminstion);

        StringBuilder       sqlBuilder = new StringBuilder();
        Map<String, Object> params     = new HashMap<>();

        populateSQLAndParams(sqlBuilder, params, manufacturerCode, codes, perfDeminstion, monthWithin, limit);

        log.debug("getAverageScore SQL {} --params: {}", sqlBuilder, params);

        List<Map<String, Object>> found = this.getNamedParameterJdbcTemplate().queryForList(sqlBuilder.toString(), params);

        if (CollectionUtils.isEmpty(found)) {
            log.warn("getAverageScore result: -1, has no performance record.");
            return BigDecimal.valueOf(-1L);
        }

        return calcAverage(perfDeminstion, found);
    }

    private static BigDecimal calcAverage(String perfDeminstion, List<Map<String, Object>> list) {
        BigDecimal result = BigDecimal.valueOf(
                list.stream()
                        .map(m -> m.get(perfDeminstion))
                        .map(BigDecimal.class::cast)
                        .map(BigDecimal::doubleValue)
                        .collect(Collectors.averagingDouble(Double::doubleValue))
        );

        return result.setScale(2, RoundingMode.HALF_UP);
    }

    private static void populateSQLAndParams(StringBuilder sqlBuilder, Map<String, Object> params,
                                             String manufacturerCode, String codes, String perfDeminstion,
                                             int monthWithin, int limit) {
        String sql =
                //@formatter:off
                "SELECT " +
                        "TB.ID,  " +
                        "TB.SCORE"+perfDeminstion+" "+perfDeminstion+" " +
                "FROM PERF_SCORE TB " +
                        "LEFT JOIN MANUFACTURER M ON M.ID  = TB.MANUFACTURERID " +
                        "LEFT JOIN CATEGORYS S ON S.CODES  = TB.CODES " +
                "WHERE TB.MANUFACTURERTYPE  = 'AML' " +
                        "AND TB.SCORE"+perfDeminstion+" IS NOT NULL " +
                        "AND M.CODE = :MCODE " +
                        "AND TB.CODES = :CODES ";
                //@formatter:on

        params.put("MCODE", manufacturerCode);
        params.put("CODES", codes);

        if (monthWithin > 0) {
            sql += "AND TB.CREATED_ON >= :CREATEDON ";
            params.put("CREATEDON", DateUtils.getMonthBefore(monthWithin));
        }

        if (limit > 0) {
            sql += " LIMIT :LIMIT ";
            params.put("LIMIT", limit);
        }

        sqlBuilder.append(sql);

    }

    private static void validate(String manufacturerCode, String codes, String perfDeminstion) {
        Assert.hasText(manufacturerCode, "须提供 制造商编号");
        Assert.hasText(codes, "须提供 小品类编号");
        Assert.hasText(perfDeminstion, "须提供 绩效维度, PERF_DIMENSION");
    }

}
