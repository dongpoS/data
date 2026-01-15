package sap.coe.networkspendmgt.services.impl;

import com.alibaba.fastjson.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.compress.utils.Lists;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.util.CollectionUtils;
import sap.coe.networkspendmgt.Constants;

import sap.coe.networkspendmgt.constant.CommonConst;
import sap.coe.networkspendmgt.next.dto.PagingSorting;
import sap.coe.networkspendmgt.next.dto.PerformanceIndicatorDto.PerformanceIndicatorThresholdHeaderDetailsDto;
import sap.coe.networkspendmgt.next.dto.PerformanceIndicatorDto.PerformanceIndicatorThresholdHeaderDto;
import sap.coe.networkspendmgt.next.dto.Result;
import sap.coe.networkspendmgt.next.dto.SearchPageData;
import sap.coe.networkspendmgt.next.security.SecurityUtils;
import sap.coe.networkspendmgt.services.*;
import sap.coe.networkspendmgt.services.model.*;
import sap.coe.networkspendmgt.services.model.base.batchRule.IndicatorRuleGenerator;
import sap.coe.networkspendmgt.services.portal.PortalService;
import sap.coe.networkspendmgt.services.portal.bean.SubmitFlowReq;

import javax.annotation.Resource;

import java.util.*;
import java.util.stream.Collectors;

import static sap.coe.networkspendmgt.helper.SQLHelper.appendEqualIfExisted;


@Repository
@Slf4j
public class PerformanceIndicatorThresholdServiceImpl extends BaseServiceImpl<PerformanceIndicatorThreshold> implements PerformanceIndicatorThresholdService {

    /**
     * @see sap.coe.networkspendmgt.services.query.ConditionBuilder
     */
    private static final String[] FIELDS_FILTERING = new String[]{"[codes","year","manufacturerType","indicatorId"};

    public static final String THRESHOLD = "目标值";

    public static final String BOTTOMLINE = "底线值";

    @Resource
    private BaseSearchService baseSearchService;

    @Resource
    private PerformanceIndicatorService performanceIndicatorService;

    @Autowired
    private PortalService portalService;

    @Autowired
    private PerformanceApproveService approveService;

    @Autowired
    private UserService userService;

    @Autowired
    private UserUserRoleRelService userUserRoleRelService;

    @Value("${portal.url.thresholdView}")
    private String urlThresholdView;
    @Value("${portal.url.bottomLineView}")
    private String urlBottomLineView;

    @Override
    public String[] getFilteringFields() {
        return FIELDS_FILTERING;
    }

    @Override
    public SearchPageData<PerformanceIndicatorThresholdHeaderDto> listPerformanceIndicatorThresholdWithQ(PerformanceIndicatorThresholdHeaderDetailsDto dto,int userId,int batchId, PagingSorting sorting) {
            PerformanceIndicator performanceIndicatorBiMaterial = performanceIndicatorService.getByAttributes(" INDICATOR_CODE =? ",Constants.INDICATOR_CODE_BI_ACCEPTANCE_RATE_OF_INCOMING_MATERIAL);
        String sql = "SELECT DISTINCT T.codeL,\n" +
                "       T.nameL,\n" +
                "       T.codeM,\n" +
                "       T.nameM,\n" +
                "       T.codeS,\n" +
                "       T.nameS,\n" +
                "       T.NAME,\n" +
                "       T.MANUFACTURERCODE,\n" +
                "       T.MANUFACTURERID,\n" +
                "       T.manufacturerType,\n" +
                "       T.tqdc\n" +
                "FROM (SELECT l.codeL,\n" +
                "             l.nameL,\n" +
                "             m.codeM,\n" +
                "             m.nameM,\n" +
                "             s.codeS,\n" +
                "             s.nameS,\n" +
                "             mr.NAME,\n" +
                "             mr.CODE MANUFACTURERCODE,\n" +
                "             mr.id   MANUFACTURERID,\n" +
                "             'AML'   manufacturerType,\n" +
                "             'Q#'    tqdc\n" +
                "      FROM perf_categorys_rater PCR\n" +
                "               INNER JOIN categorys s ON PCR.codes = s.codeS\n" +
                "               INNER JOIN categorym m ON s.parentCodeM = m.codeM\n" +
                "               INNER JOIN categoryl l ON m.parentCodeL = l.codeL\n" +
                "               INNER JOIN MAP_CATEGORYS_NTON_MANUFACTURER mcnm ON mcnm.CATEGORYSCODE = s.CODES\n" +
                "               INNER JOIN MANUFACTURER mr ON mr.CODE = mcnm.MANUFACTURERCODE\n" +
                "      WHERE PCR.QRATERUSERID = :USER_ID AND mcnm.deleted = 0 AND l.deleted = 0 AND m.deleted = 0 AND s.deleted = 0\n" +
                "      UNION ALL\n" +
                "      SELECT l.codeL,\n" +
                "             l.nameL,\n" +
                "             m.codeM,\n" +
                "             m.nameM,\n" +
                "             s.codeS,\n" +
                "             s.nameS,\n" +
                "             mr.NAME,\n" +
                "             mr.CODE MANUFACTURERCODE,\n" +
                "             mr.id   MANUFACTURERID,\n" +
                "             'AVL'   manufacturerType,\n" +
                "             'Q#'    tqdc\n" +
                "      FROM perf_categorys_rater PCR\n" +
                "               INNER JOIN categorys s ON PCR.codes = s.codeS\n" +
                "               INNER JOIN categorym m ON s.parentCodeM = m.codeM\n" +
                "               INNER JOIN categoryl l ON m.parentCodeL = l.codeL\n" +
                "               INNER JOIN MANUFACTURER_SUPPLIER_REL msr ON msr.CATEGORYSCODE = s.CODES\n" +
                "               INNER JOIN SUPPLIER mr ON mr.CODE = msr.suppliercode\n" +
                "      WHERE PCR.QRATERUSERID = :USER_ID AND msr.deleted = 0 AND l.deleted = 0 AND m.deleted = 0 AND s.deleted = 0) T\n" +
                "WHERE 1 = 1\n" +
                "  AND EXISTS(SELECT *\n" +
                "             FROM PERF_BI_SOURCEDATA pbs\n" +
                "             WHERE PBS.BATCHID = :BATCHID\n" +
                "               AND PBS.CODES = T.CODES\n" +
                "               AND PBS.MANUFACTURERID = T.MANUFACTURERID\n" +
                "               AND PBS.INDICATORID = :INDICATORID)";

        sql = sql.replaceAll(":USER_ID","'"+userId+"'");
        sql = sql.replaceAll(":INDICATORID","'"+performanceIndicatorBiMaterial.getId()+"'");
        sql = sql.replaceAll(":BATCHID","'"+batchId+"'");
        List<Object> params = Lists.newArrayList();
        StringBuilder sb = new StringBuilder(sql);
        buildWhereAndParams(dto,sb,params);
        return baseSearchService.queryPageData(sb.toString(), params,sorting, PerformanceIndicatorThresholdHeaderDto.class);
    }

    @Override
    public SearchPageData<PerformanceIndicatorThresholdHeaderDto> listPerformanceIndicatorThresholdWithD(PerformanceIndicatorThresholdHeaderDetailsDto dto,int userId,int batchId, PagingSorting sorting) {
        PerformanceIndicator performanceIndicatorBiMaterial = performanceIndicatorService.getByAttributes(" INDICATOR_CODE =? ",Constants.INDICATOR_CODE_BI_ACCEPTANCE_RATE_OF_INCOMING_MATERIAL);
        String sql = "SELECT DISTINCT T.codeL,\n" +
                "       T.nameL,\n" +
                "       T.codeM,\n" +
                "       T.nameM,\n" +
                "       T.codeS,\n" +
                "       T.nameS,\n" +
                "       T.NAME,\n" +
                "       T.MANUFACTURERCODE,\n" +
                "       T.MANUFACTURERID,\n" +
                "       T.manufacturerType,\n" +
                "       T.tqdc\n" +
                "FROM (SELECT l.codeL,\n" +
                "             l.nameL,\n" +
                "             m.codeM,\n" +
                "             m.nameM,\n" +
                "             s.codeS,\n" +
                "             s.nameS,\n" +
                "             mr.NAME,\n" +
                "             mr.CODE MANUFACTURERCODE,\n" +
                "             mr.id   MANUFACTURERID,\n" +
                "             'AML'   manufacturerType,\n" +
                "             'D#'    tqdc\n" +
                "      FROM perf_categorys_rater PCR\n" +
                "               INNER JOIN categorys s ON PCR.codes = s.codeS\n" +
                "               INNER JOIN categorym m ON s.parentCodeM = m.codeM\n" +
                "               INNER JOIN categoryl l ON m.parentCodeL = l.codeL\n" +
                "               INNER JOIN MAP_CATEGORYS_NTON_MANUFACTURER mcnm ON mcnm.CATEGORYSCODE = s.CODES\n" +
                "               INNER JOIN MANUFACTURER mr ON mr.CODE = mcnm.MANUFACTURERCODE\n" +
                "      WHERE PCR.DRATERUSERID = :USER_ID AND mcnm.deleted = 0 AND l.deleted = 0 AND m.deleted = 0 AND s.deleted = 0\n" +
                "      UNION ALL\n" +
                "      SELECT l.codeL,\n" +
                "             l.nameL,\n" +
                "             m.codeM,\n" +
                "             m.nameM,\n" +
                "             s.codeS,\n" +
                "             s.nameS,\n" +
                "             mr.NAME,\n" +
                "             mr.CODE MANUFACTURERCODE,\n" +
                "             mr.id   MANUFACTURERID,\n" +
                "             'AVL'   manufacturerType,\n" +
                "             'D#'    tqdc\n" +
                "      FROM perf_categorys_rater PCR\n" +
                "               INNER JOIN categorys s ON PCR.codes = s.codeS\n" +
                "               INNER JOIN categorym m ON s.parentCodeM = m.codeM\n" +
                "               INNER JOIN categoryl l ON m.parentCodeL = l.codeL\n" +
                "               INNER JOIN MANUFACTURER_SUPPLIER_REL msr ON msr.CATEGORYSCODE = s.CODES\n" +
                "               INNER JOIN SUPPLIER mr ON mr.CODE = msr.suppliercode\n" +
                "      WHERE PCR.DRATERUSERID = :USER_ID AND msr.deleted = 0 AND l.deleted = 0 AND m.deleted = 0 AND s.deleted = 0) T\n" +
                "WHERE 1 = 1\n" +
                "  AND EXISTS(SELECT *\n" +
                "             FROM PERF_BI_SOURCEDATA pbs\n" +
                "             WHERE PBS.BATCHID = :BATCHID\n" +
                "               AND PBS.CODES = T.CODES\n" +
                "               AND PBS.MANUFACTURERID = T.MANUFACTURERID\n" +
                "               AND PBS.INDICATORID = :INDICATORID)";

        sql = sql.replaceAll(":USER_ID","'"+userId+"'");
        sql = sql.replaceAll(":INDICATORID","'"+performanceIndicatorBiMaterial.getId()+"'");
        sql = sql.replaceAll(":BATCHID","'"+batchId+"'");
        List<Object> params = Lists.newArrayList();
        StringBuilder sb = new StringBuilder(sql);
        buildWhereAndParams(dto,sb,params);
        return baseSearchService.queryPageData(sb.toString(),params,sorting, PerformanceIndicatorThresholdHeaderDto.class);
    }

    @Override
    public SearchPageData<PerformanceIndicatorThresholdHeaderDto> listPerformanceIndicatorThresholdWithT(PerformanceIndicatorThresholdHeaderDetailsDto dto,int userId,int batchId, PagingSorting sorting) {
        String sql = "SELECT DISTINCT T.codeL,\n" +
                "       T.nameL,\n" +
                "       T.codeM,\n" +
                "       T.nameM,\n" +
                "       T.codeS,\n" +
                "       T.nameS,\n" +
                "       T.NAME,\n" +
                "       T.MANUFACTURERCODE,\n" +
                "       T.MANUFACTURERID,\n" +
                "       T.manufacturerType,\n" +
                "       T.tqdc\n" +
                "FROM (SELECT l.codeL,\n" +
                "             l.nameL,\n" +
                "             m.codeM,\n" +
                "             m.nameM,\n" +
                "             s.codeS,\n" +
                "             s.nameS,\n" +
                "             mr.NAME,\n" +
                "             mr.CODE MANUFACTURERCODE,\n" +
                "             mr.id   MANUFACTURERID,\n" +
                "             'AML'   manufacturerType,\n" +
                "             'T#'    tqdc\n" +
                "      FROM perf_categorys_rater PCR\n" +
                "               INNER JOIN categorys s ON PCR.codes = s.codeS\n" +
                "               INNER JOIN categorym m ON s.parentCodeM = m.codeM\n" +
                "               INNER JOIN categoryl l ON m.parentCodeL = l.codeL\n" +
                "               INNER JOIN MAP_CATEGORYS_NTON_MANUFACTURER mcnm ON mcnm.CATEGORYSCODE = s.CODES\n" +
                "               INNER JOIN MANUFACTURER mr ON mr.CODE = mcnm.MANUFACTURERCODE\n" +
                "      WHERE PCR.TRATERUSERID = :USER_ID AND mcnm.deleted = 0 AND l.deleted = 0 AND m.deleted = 0 AND s.deleted = 0\n" +
                "      UNION ALL\n" +
                "      SELECT l.codeL,\n" +
                "             l.nameL,\n" +
                "             m.codeM,\n" +
                "             m.nameM,\n" +
                "             s.codeS,\n" +
                "             s.nameS,\n" +
                "             mr.NAME,\n" +
                "             mr.CODE MANUFACTURERCODE,\n" +
                "             mr.id   MANUFACTURERID,\n" +
                "             'AVL'   manufacturerType,\n" +
                "             'T#'    tqdc\n" +
                "      FROM perf_categorys_rater PCR\n" +
                "               INNER JOIN categorys s ON PCR.codes = s.codeS\n" +
                "               INNER JOIN categorym m ON s.parentCodeM = m.codeM\n" +
                "               INNER JOIN categoryl l ON m.parentCodeL = l.codeL\n" +
                "               INNER JOIN MANUFACTURER_SUPPLIER_REL msr ON msr.CATEGORYSCODE = s.CODES\n" +
                "               INNER JOIN SUPPLIER mr ON mr.CODE = msr.suppliercode\n" +
                "      WHERE PCR.TRATERUSERID = :USER_ID AND msr.deleted = 0 AND l.deleted = 0 AND m.deleted = 0 AND s.deleted = 0) T\n" +
                "WHERE 1 = 1\n" +
                "  AND EXISTS(SELECT *\n" +
                "             FROM PERF_BI_SOURCEDATA pbs\n" +
                "             WHERE PBS.BATCHID IN (:BATCHID)\n" +
                "               AND PBS.CODES = T.CODES\n" +
                "               AND PBS.MANUFACTURERID = T.MANUFACTURERID)";

        sql = sql.replaceAll(":USER_ID","'"+userId+"'");
        String batchIn = IndicatorRuleGenerator.getBatchLast(batchId, 6);
        sql = sql.replaceAll(":BATCHID",batchIn);
        List<Object> params = Lists.newArrayList();
        StringBuilder sb = new StringBuilder(sql);
        buildWhereAndParams(dto,sb,params);
        return baseSearchService.queryPageData(sb.toString(), params,sorting, PerformanceIndicatorThresholdHeaderDto.class);
    }

    @Override
    public SearchPageData<PerformanceIndicatorThresholdHeaderDto> listPerformanceIndicatorThresholdWithC(PerformanceIndicatorThresholdHeaderDetailsDto dto,int userId,int batchId, PagingSorting sorting) {
        PerformanceIndicator performanceIndicatorBiMaterial =
                performanceIndicatorService.getByAttributes(" INDICATOR_CODE =? ",Constants.INDICATOR_CODE_BI_COST_REDUCTION_RATE);
       String sql = "SELECT DISTINCT T.codeL,\n" +
               "       T.nameL,\n" +
               "       T.codeM,\n" +
               "       T.nameM,\n" +
               "       T.codeS,\n" +
               "       T.nameS,\n" +
               "       T.NAME,\n" +
               "       T.MANUFACTURERCODE,\n" +
               "       T.MANUFACTURERID,\n" +
               "       T.manufacturerType,\n" +
               "       T.tqdc\n" +
               "FROM (SELECT l.codeL,\n" +
               "             l.nameL,\n" +
               "             m.codeM,\n" +
               "             m.nameM,\n" +
               "             s.codeS,\n" +
               "             s.nameS,\n" +
               "             mr.NAME,\n" +
               "             mr.CODE MANUFACTURERCODE,\n" +
               "             mr.id   MANUFACTURERID,\n" +
               "             'AML'   manufacturerType,\n" +
               "             'C#'    tqdc\n" +
               "      FROM perf_categorys_rater PCR\n" +
               "               INNER JOIN categorys s ON PCR.codes = s.codeS\n" +
               "               INNER JOIN categorym m ON s.parentCodeM = m.codeM\n" +
               "               INNER JOIN categoryl l ON m.parentCodeL = l.codeL\n" +
               "               INNER JOIN MAP_CATEGORYS_NTON_MANUFACTURER mcnm ON mcnm.CATEGORYSCODE = s.CODES\n" +
               "               INNER JOIN MANUFACTURER mr ON mr.CODE = mcnm.MANUFACTURERCODE\n" +
               "      WHERE PCR.CRATERUSERID = :USER_ID AND mcnm.deleted = 0 AND l.deleted = 0 AND m.deleted = 0 AND s.deleted = 0\n" +
               "      UNION ALL\n" +
               "      SELECT l.codeL,\n" +
               "             l.nameL,\n" +
               "             m.codeM,\n" +
               "             m.nameM,\n" +
               "             s.codeS,\n" +
               "             s.nameS,\n" +
               "             mr.NAME,\n" +
               "             mr.CODE MANUFACTURERCODE,\n" +
               "             mr.id   MANUFACTURERID,\n" +
               "             'AVL'   manufacturerType,\n" +
               "             'C#'    tqdc\n" +
               "      FROM perf_categorys_rater PCR\n" +
               "               INNER JOIN categorys s ON PCR.codes = s.codeS\n" +
               "               INNER JOIN categorym m ON s.parentCodeM = m.codeM\n" +
               "               INNER JOIN categoryl l ON m.parentCodeL = l.codeL\n" +
               "               INNER JOIN MANUFACTURER_SUPPLIER_REL msr ON msr.CATEGORYSCODE = s.CODES\n" +
               "               INNER JOIN SUPPLIER mr ON mr.CODE = msr.suppliercode\n" +
               "      WHERE PCR.CRATERUSERID = :USER_ID AND msr.deleted = 0 AND l.deleted = 0 AND m.deleted = 0 AND s.deleted = 0) T\n" +
               "WHERE 1 = 1\n" +
               "  AND EXISTS(SELECT *\n" +
               "             FROM PERF_BI_SOURCEDATA pbs\n" +
               "             WHERE PBS.BATCHID IN (:BATCHID)\n" +
               "               AND PBS.CODES = T.CODES\n" +
               "               AND PBS.MANUFACTURERID = T.MANUFACTURERID\n" +
               "               AND PBS.INDICATORID = :INDICATORID)";

        sql = sql.replaceAll(":USER_ID","'"+userId+"'");
        sql = sql.replaceAll(":INDICATORID","'"+performanceIndicatorBiMaterial.getId()+"'");
        String batchIn = IndicatorRuleGenerator.getBatchLast(batchId, 3);
        sql = sql.replaceAll(":BATCHID",batchIn);
        List<Object> params = Lists.newArrayList();
        StringBuilder sb = new StringBuilder(sql);
        buildWhereAndParams(dto,sb,params);
        return baseSearchService.queryPageData(sb.toString(),params,sorting, PerformanceIndicatorThresholdHeaderDto.class);
    }

    private void buildWhereAndParams(PerformanceIndicatorThresholdHeaderDetailsDto dto, StringBuilder SQL_WHERE, List<Object> params) {
        if (dto == null)
            return;

        appendEqualIfExisted(" and T.codeL=? ", dto.getCodeL(), SQL_WHERE, params);
        appendEqualIfExisted(" and T.codeM=? ", dto.getCodeM(), SQL_WHERE, params);
        appendEqualIfExisted(" and T.codeS=? ", dto.getCodeS(), SQL_WHERE, params);
        appendEqualIfExisted(" and T.manufacturerType=? ", dto.getManufacturerType(), SQL_WHERE, params);
        if(StringUtils.isNotBlank(dto.getManufacturerName())) {
            SQL_WHERE.append(" and T.NAME like '%"+dto.getManufacturerName()+"%' ");
        }
        if(StringUtils.isNotBlank(dto.getManufacturerCode())) {
            SQL_WHERE.append(" and T.MANUFACTURERCODE like '%"+dto.getManufacturerCode()+"%' ");
        }
    }

    @Override
    public Result cmBApprove() {
        return approve(BOTTOMLINE);
    }

    @Override
    public Result cmApprove() {
        return approve(THRESHOLD);
    }

    private Result checkApprove(String approveTitle) {
        User user = SecurityUtils.getCurrentUser();
        List<String> dimensionIn = getDimensionIn();
        StringJoiner sj = new StringJoiner("','");
        dimensionIn.forEach(obj->sj.add(obj));
        String isMustCol = "ISMUSTTHRESHOLD";
        String valueCol = "THRESHOLD";
        if(BOTTOMLINE.equals(approveTitle)) {
            isMustCol = "ISMUSTBOTTOMLINE";
            valueCol = "BOTTOMLINE";
        }
        StringBuilder stringBuilder = new StringBuilder();
        stringBuilder.append("SELECT * FROM PERF_INDICATOR WHERE DIMENSION IN ('"+sj.toString()+"') AND "+isMustCol+" = 'Y' AND ISDEL = 'N'");
        List<PerformanceIndicator> performanceIndicatorList = jdbcTemplate.query(stringBuilder.toString(), new BeanPropertyRowMapper<PerformanceIndicator>(PerformanceIndicator.class));
        //没有必须输入项，通过验证
        if(CollectionUtils.isEmpty(performanceIndicatorList)) {
            return null;
        }
        //检查制造商数据
        stringBuilder = new StringBuilder();
        stringBuilder.append("SELECT m.CODE, pcr.CODES, pit."+valueCol+" VAL, pi.INDICATOR_CODE, pit.APPROVESTATUS, pit.APPROVESTATUSC, pit.APPROVESTATUSD,pit.BAPPROVESTATUS, pit.BAPPROVESTATUSC, pit.BAPPROVESTATUSD FROM PERF_CATEGORYS_RATER pcr")
                .append(" JOIN MANUFACTURER_SUPPLIER_REL msr ON pcr.CODES = msr.CATEGORYSCODE ")
                .append(" JOIN MANUFACTURER m ON m.CODE = msr.MANUFACTURECODE")
                .append(" LEFT JOIN PERF_INDICATOR_THRESHOLD pit ON pit.MANUFACTURERID = m.ID AND pit.MANUFACTURERTYPE = 'AML' AND pit.CODES = pcr.CODES")
                .append(" LEFT JOIN PERF_INDICATOR pi ON pi.ID = pit.INDICATORID")
                .append(" WHERE (pcr.TRATERUSERID = "+user.getId()+" OR pcr.QRATERUSERID = "+user.getId()+" OR pcr.DRATERUSERID = "+user.getId()+" OR pcr.CRATERUSERID = "+user.getId()+")")
                .append(" AND pi.DIMENSION IN ('"+sj.toString()+"')")
                .append(" AND pi."+isMustCol+" = 'Y' AND pi.ISDEL = 'N'");
        List<Map<String, Object>> list = jdbcTemplate.queryForList(stringBuilder.toString());
        stringBuilder = new StringBuilder();
        stringBuilder.append("SELECT m.CODE, pcr.CODES, pit."+valueCol+" VAL, pi.INDICATOR_CODE, pit.APPROVESTATUS, pit.APPROVESTATUSC, pit.APPROVESTATUSD,pit.BAPPROVESTATUS, pit.BAPPROVESTATUSC, pit.BAPPROVESTATUSD FROM PERF_CATEGORYS_RATER pcr")
                .append(" JOIN MANUFACTURER_SUPPLIER_REL msr ON pcr.CODES = msr.CATEGORYSCODE ")
                .append(" JOIN SUPPLIER m ON m.CODE = msr.SUPPLIERCODE")
                .append(" LEFT JOIN PERF_INDICATOR_THRESHOLD pit ON pit.MANUFACTURERID = m.ID AND pit.MANUFACTURERTYPE = 'AVL' AND pit.CODES = pcr.CODES")
                .append(" LEFT JOIN PERF_INDICATOR pi ON pi.ID = pit.INDICATORID")
                .append(" WHERE (pcr.TRATERUSERID = "+user.getId()+" OR pcr.QRATERUSERID = "+user.getId()+" OR pcr.DRATERUSERID = "+user.getId()+" OR pcr.CRATERUSERID = "+user.getId()+")")
                .append(" AND pi.DIMENSION IN ('"+sj.toString()+"')")
                .append(" AND pi."+isMustCol+" = 'Y' AND pi.ISDEL = 'N'");
        List<Map<String, Object>> list2 = jdbcTemplate.queryForList(stringBuilder.toString());
        list.addAll(list2);
        Map<String, List<Object>> resultMap = new HashMap<>();
        for(Map<String, Object> map : list) {
            String indCode = (String)map.get("INDICATOR_CODE");
            Object value = map.get("VAL");
            if(indCode == null || value == null) {
                return Result.error("存在没有填写的必填指标项,请先填写在提交审核!");
            }
            if(dimensionIn.contains(CommonConst.Dimension.T.getCode()) || dimensionIn.contains(CommonConst.Dimension.Q.getCode())) {
                String approveCol = "APPROVESTATUS";
                if(BOTTOMLINE.equals(approveTitle)) {
                    approveCol = "BAPPROVESTATUS";
                }
                if(!CommonConst.ApproveStatus.SUBMIT.getCode().equals((String)map.get(approveCol))) {
                    return Result.error("审核状态不是【未审核】,不可以提交审核!");
                }
            }
            if(dimensionIn.contains(CommonConst.Dimension.D.getCode())) {
                String approveCol = "APPROVESTATUSD";
                if(BOTTOMLINE.equals(approveTitle)) {
                    approveCol = "BAPPROVESTATUSD";
                }
                if(!CommonConst.ApproveStatus.SUBMIT.getCode().equals((String)map.get(approveCol))) {
                    return Result.error("审核状态不是【未审核】,不可以提交审核!");
                }
            }
            if(dimensionIn.contains(CommonConst.Dimension.C.getCode())) {
                String approveCol = "APPROVESTATUSC";
                if(BOTTOMLINE.equals(approveTitle)) {
                    approveCol = "BAPPROVESTATUSC";
                }
                if(!CommonConst.ApproveStatus.SUBMIT.getCode().equals((String)map.get(approveCol))) {
                    return Result.error("审核状态不是【未审核】,不可以提交审核!");
                }
            }
            String key = ((String)map.get("CODE"))+(String)map.get("CODES");
            if(resultMap.containsKey(key)) {
                resultMap.get(key).add(value);
            } else {
                List<Object> ls = new ArrayList<>();
                ls.add(value);
                resultMap.put(key, ls);
            }
        }
        for(Map.Entry<String, List<Object>> entry : resultMap.entrySet()) {
            if(entry.getValue().size() < performanceIndicatorList.size()) {
                return Result.error("存在没有填写的必填指标项,请先填写在提交审核!");
            }
        }
        return null;
    }

    private List<String> getDimensionIn() {
        User user = SecurityUtils.getCurrentUser();
        List<String> roleUids = userService.getUserRole(user).stream().map(obj->obj.getUid()).collect(Collectors.toList());
        List<String> dimensionList = new ArrayList<>();
        if(roleUids.contains(Constants.ROLE_TQC)||roleUids.contains(Constants.ROLE_TQC_TECHNICAL_MANAGER)){
            dimensionList.add(CommonConst.Dimension.T.getCode());
            dimensionList.add(CommonConst.Dimension.Q.getCode());
        }
        if(roleUids.contains(Constants.ROLE_BUYER)){
            dimensionList.add(CommonConst.Dimension.D.getCode());
        }
        if(roleUids.contains(Constants.ROLE_SOURCING)) {
            dimensionList.add(CommonConst.Dimension.C.getCode());
        }
        return dimensionList;
    }

    private Result approve(String approveTitle) {
        Result checkResult = checkApprove(approveTitle);
        if(checkResult != null) {
            return checkResult;
        }
        //获取请求内容
        SubmitFlowReq submitFlowReq = getSubmitFlowReq(approveTitle);
        if(StringUtils.isBlank(submitFlowReq.getFCMApproerUserNo())) {
            Result result = new Result();
            result.setE(1);
            result.setMsg("提交CM审核失败,请配置CM审批人!");
            return result;
        }
        String portalFlowNo = null;
        try {
            portalFlowNo = portalService.submitFlow(submitFlowReq);
        } catch (Exception e) {
            log.error("提交CM审核异常，当前提交人：{}", SecurityUtils.getCurrentUser().getUsername(), e);
        }
        if(StringUtils.isEmpty(portalFlowNo)) {
            Result result = new Result();
            result.setE(1);
            result.setMsg("提交CM审核Portal异常");
            return result;
        }
        //保存到PerformanceApprove表
        PerformanceApprove performanceApprove = getPerformanceApprove(submitFlowReq.getAriabaFlowNo(), portalFlowNo, approveTitle);
        approveService.save(performanceApprove);
        //更新审核状态为审核中
        User user = SecurityUtils.getCurrentUser();
        String approveStatusCol = getApproveStatusCol(user, approveTitle);
        updateApproveStatus(approveStatusCol, user.getId(), CommonConst.ApproveStatus.APPROVING.getCode(), CommonConst.ApproveStatus.SUBMIT.getCode());
        //返回结果
        Result result = new Result();
        result.setE(0);
        result.setMsg("提交CM审核成功");
        return result;
    }

    private String getApproveStatusCol(User user, String approveTitle) {
        List<String> roleUids = userService.getUserRole(user).stream().map(obj->obj.getUid()).collect(Collectors.toList());
        if(roleUids.contains(Constants.ROLE_TQC)||roleUids.contains(Constants.ROLE_TQC_TECHNICAL_MANAGER)){
            if(THRESHOLD.equals(approveTitle))
                return "APPROVESTATUS";
            return "BAPPROVESTATUS";
        }
        if(roleUids.contains(Constants.ROLE_BUYER)){
            if(THRESHOLD.equals(approveTitle))
                return "APPROVESTATUSD";
            return "BAPPROVESTATUSD";
        }
        if(THRESHOLD.equals(approveTitle))
            return "APPROVESTATUSC";
        return "BAPPROVESTATUSC";
    }

    private void updateApproveStatus(String approveStatusCol, Long userId, String approveStatus, String currentApproveStatus) {
        List<PerformanceCategorySRater> pcsrList = searchPcsrList(userId);
        String updateSql = "UPDATE PERF_INDICATOR_THRESHOLD SET "+approveStatusCol+" = ? WHERE CODES = ? AND "+approveStatusCol+" = ? AND INDICATORID IN (SELECT ID FROM PERF_INDICATOR WHERE DIMENSION = ?)";
        pcsrList.forEach(pcsr -> {
            if(userId.equals(pcsr.getTraterUserId())) {
                getJDBCTemplate().update(updateSql, approveStatus, pcsr.getCodes(), currentApproveStatus,CommonConst.Dimension.T.getCode());
            }
            if(userId.equals(pcsr.getQraterUserId())) {
                getJDBCTemplate().update(updateSql, approveStatus, pcsr.getCodes(), currentApproveStatus,CommonConst.Dimension.Q.getCode());
            }
            if(userId.equals(pcsr.getDraterUserId())) {
                getJDBCTemplate().update(updateSql, approveStatus, pcsr.getCodes(), currentApproveStatus,CommonConst.Dimension.D.getCode());
            }
            if(userId.equals(pcsr.getCraterUserId())) {
                getJDBCTemplate().update(updateSql, approveStatus, pcsr.getCodes(), currentApproveStatus,CommonConst.Dimension.C.getCode());
            }
        });
    }

    /**
     * 根据用户i查询用户负责的小品类
     * @param userId
     * @return
     */
    private List<PerformanceCategorySRater> searchPcsrList(Long userId) {
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT * FROM PERF_CATEGORYS_RATER WHERE")
                .append(" TRATERUSERID = ").append(userId)
                .append(" OR QRATERUSERID = ").append(userId)
                .append(" OR DRATERUSERID = ").append(userId)
                .append(" OR CRATERUSERID = ").append(userId);
        List<PerformanceCategorySRater> pcsrList = getJDBCTemplate().query(sql.toString(), new BeanPropertyRowMapper<PerformanceCategorySRater>(PerformanceCategorySRater.class));
        return pcsrList;
    }

    private PerformanceApprove getPerformanceApprove(String aribaFlowNo, String portalFlowNo, String approveTitle) {
        PerformanceApprove performanceApprove = new PerformanceApprove();
        performanceApprove.setUserName(SecurityUtils.getCurrentUser().getUsername());
        performanceApprove.setType(CommonConst.CMApproveType.THRESHOLD.getCode());
        performanceApprove.setAribaFlowNo(aribaFlowNo);
        performanceApprove.setPortalFlowNo(portalFlowNo);
        JSONObject jsonObject = new JSONObject();
        jsonObject.put("type", approveTitle);
        performanceApprove.setParamJson(jsonObject.toJSONString());
        performanceApprove.setStatus(CommonConst.ApproveStatus.APPROVING.getCode());
        return performanceApprove;
    }

    /**
     * 构造portal审核的请求内容
     * @return
     */
    private SubmitFlowReq getSubmitFlowReq(String approveTitle) {
        User user = SecurityUtils.getCurrentUser();
        user = userService.getByUsername(user.getUsername());
        SubmitFlowReq req = new SubmitFlowReq();
        req.setAriabaFlowNo(UUID.randomUUID().toString());
        req.setFGYSProcAppUserName(user.getName());
        req.setFGYSProcAppUserNo(user.getUsername());
        req.setFCreateUserName(user.getName());
        req.setFCreateUserNo(user.getUsername());
        req.setFProcInsName("【"+user.getName()+"】发起的供应商绩效"+approveTitle+"审批流程");
        req.setFType(CommonConst.CMApproveType.THRESHOLD.getMsg());
        if(THRESHOLD.equals(approveTitle)) {
            req.setFMapLink(String.format(urlThresholdView, user.getUsername()));
        } else {
            req.setFMapLink(String.format(urlBottomLineView, user.getUsername()));
        }
        req.setFIsDGrade("否");
        req.setFProcessSpecificContent("【"+user.getName()+"】申请修改供应商绩效"+approveTitle);
        List<PerformanceCategorySRater> pcsrList = searchPcsrList(user.getId());
        Set<String> codes = pcsrList.stream().map(obj->obj.getCodes()).collect(Collectors.toSet());
        Set<String> cmUsernames = userUserRoleRelService.getCMUsernameByCodes(codes);
        StringJoiner cmSj = new StringJoiner(",");
        cmUsernames.forEach(cmUsername->cmSj.add(cmUsername));
        req.setFCMApproerUserNo(cmSj.toString());
        Set<String> cdUsernames = userUserRoleRelService.getCDUsernameByCodes(codes);
        StringJoiner cdSj = new StringJoiner(",");
        cdUsernames.forEach(cdUsername->cdSj.add(cdUsername));
        req.setFCDApproverUserNo(cdSj.toString());
        return req;
    }

    @Override
    public void receiveAuditResult(PerformanceApprove performanceApprove) {
        User user = userService.getByAttributes("USERNAME = ?", performanceApprove.getUserName());
        String json = performanceApprove.getParamJson();
        JSONObject jsonObject = JSONObject.parseObject(json);
        String type = jsonObject.getString("type");
        String approveStatusCol = getApproveStatusCol(user, type);
        updateApproveStatus(approveStatusCol, user.getId(), performanceApprove.getStatus(), CommonConst.ApproveStatus.APPROVING.getCode());
    }
}
