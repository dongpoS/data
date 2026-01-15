package sap.coe.networkspendmgt.services.impl;

import com.google.common.collect.ImmutableList;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import sap.coe.networkspendmgt.Constants;
import sap.coe.networkspendmgt.bean.CategoryBean;
import sap.coe.networkspendmgt.constant.CommonConst;
import sap.coe.networkspendmgt.next.dto.PagingSorting;
import sap.coe.networkspendmgt.next.dto.PerformanceIndicatorDto.CategoryDto;
import sap.coe.networkspendmgt.next.dto.PerformanceIndicatorDto.PerformanceIndicatorWeightSearchDto;
import sap.coe.networkspendmgt.next.dto.PerformanceIndicatorDto.PerformanceIndicatorWeightUpdateDto;
import sap.coe.networkspendmgt.next.dto.Result;
import sap.coe.networkspendmgt.next.dto.SearchPageData;
import sap.coe.networkspendmgt.next.security.SecurityUtils;
import sap.coe.networkspendmgt.next.validator.CommonValidator;
import sap.coe.networkspendmgt.services.*;
import sap.coe.networkspendmgt.services.model.*;
import sap.coe.networkspendmgt.services.portal.PortalService;
import sap.coe.networkspendmgt.services.portal.bean.SubmitFlowReq;

import javax.annotation.Resource;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.stream.Collectors;

@Repository
@Slf4j
public class PerformanceIndicatorWeightServiceImpl extends BaseServiceImpl<PerformanceIndicatorWeight> implements PerformanceIndicatorWeightService {

    @Resource
    private BaseSearchService baseSearchService;
    @Autowired
    private PerformanceIndicatorService performanceIndicatorService;
    @Autowired
    private UserUserRoleRelService userUserRoleRelService;
    @Autowired
    private PerformanceApproveService approveService;
    @Autowired
    private PortalService portalService;
    @Autowired
    private UserService userService;
    @Value("${portal.url.weightView}")
    private String urlWeightView;

    @Override
    public Result cmApprove() {
        //获取请求内容
        SubmitFlowReq submitFlowReq = getSubmitFlowReq();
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
            log.error("权重提交CM审核异常，当前提交人：{}", SecurityUtils.getCurrentUser().getUsername(), e);
        }
        if(StringUtils.isEmpty(portalFlowNo)) {
            Result result = new Result();
            result.setE(1);
            result.setMsg("提交CM审核异常");
            return result;
        }
        //保存到PerformanceApprove表
        PerformanceApprove performanceApprove = getPerformanceApprove(submitFlowReq.getAriabaFlowNo(), portalFlowNo);
        approveService.save(performanceApprove);
        //更新审核状态为审核中
        User user = SecurityUtils.getCurrentUser();
        String approveStatusCol = getApproveStatusCol(user);
        updateApproveStatus(approveStatusCol, user.getId(), CommonConst.ApproveStatus.APPROVING.getCode());
        //返回结果
        Result result = new Result();
        result.setE(0);
        result.setMsg("提交CM审核成功");
        return result;
    }

    @Override
    public void receiveAuditResult(PerformanceApprove performanceApprove) {
        User user = userService.getByAttributes("USERNAME = ?", performanceApprove.getUserName());
        String approveStatusCol = getApproveStatusCol(user);
        updateApproveStatus(approveStatusCol, user.getId(), performanceApprove.getStatus());
    }

    private String getApproveStatusCol(User user) {
        List<String> roleUids = userService.getUserRole(user).stream().map(obj->obj.getUid()).collect(Collectors.toList());
        if(roleUids.contains(Constants.ROLE_TQC)||roleUids.contains(Constants.ROLE_TQC_TECHNICAL_MANAGER)){
            return "APPROVESTATUS";
        }
        if(roleUids.contains(Constants.ROLE_BUYER)){
            return "APPROVESTATUSD";
        }
        return "APPROVESTATUSC";
    }

    private void updateApproveStatus(String approveStatusCol, Long userId, String approve) {
        List<PerformanceCategorySRater> pcsrList = searchPcsrList(userId);
        String updateSql = "UPDATE PERF_INDICATOR_WEIGHT SET "+approveStatusCol+" = ? WHERE CODES = ? AND INDICATORID IN (SELECT ID FROM PERF_INDICATOR WHERE DIMENSION = ?)";
        pcsrList.forEach(pcsr -> {
            if(userId.equals(pcsr.getTraterUserId())) {
                getJDBCTemplate().update(updateSql, approve, pcsr.getCodes(), CommonConst.Dimension.T.getCode());
            }
            if(userId.equals(pcsr.getQraterUserId())) {
                getJDBCTemplate().update(updateSql, approve, pcsr.getCodes(), CommonConst.Dimension.Q.getCode());
            }
            if(userId.equals(pcsr.getDraterUserId())) {
                getJDBCTemplate().update(updateSql, approve, pcsr.getCodes(), CommonConst.Dimension.D.getCode());
            }
            if(userId.equals(pcsr.getCraterUserId())) {
                getJDBCTemplate().update(updateSql, approve, pcsr.getCodes(), CommonConst.Dimension.C.getCode());
            }
        });
    }

    private PerformanceApprove getPerformanceApprove(String aribaFlowNo, String portalFlowNo) {
        PerformanceApprove performanceApprove = new PerformanceApprove();
        performanceApprove.setUserName(SecurityUtils.getCurrentUser().getUsername());
        performanceApprove.setType(CommonConst.CMApproveType.WEIGHT.getCode());
        performanceApprove.setAribaFlowNo(aribaFlowNo);
        performanceApprove.setPortalFlowNo(portalFlowNo);
        performanceApprove.setStatus(CommonConst.ApproveStatus.APPROVING.getCode());
        return performanceApprove;
    }

    /**
     * 构造portal审核的请求内容
     * @return
     */
    private SubmitFlowReq getSubmitFlowReq() {
        User user = SecurityUtils.getCurrentUser();
        user = userService.getByUsername(user.getUsername());
        SubmitFlowReq req = new SubmitFlowReq();
        req.setAriabaFlowNo(UUID.randomUUID().toString());
        req.setFGYSProcAppUserName(user.getName());
        req.setFGYSProcAppUserNo(user.getUsername());
        req.setFCreateUserName(user.getName());
        req.setFCreateUserNo(user.getUsername());
        req.setFProcInsName("【"+user.getName()+"】发起的供应商绩效KPI权重审批流程");
        req.setFType(CommonConst.CMApproveType.WEIGHT.getMsg());
        req.setFMapLink(String.format(urlWeightView, user.getUsername()));
        req.setFIsDGrade("否");
        req.setFProcessSpecificContent("【"+user.getName()+"】申请修改供应商绩效KPI权重");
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
    @Transactional
    public Result updateByCodes(List<PerformanceIndicatorWeightUpdateDto> list) {
        //校验权重数据校验权重数据
        Result result = checkIndicatorWeightData(list);
        //不合格就返回结果
        if(result != null) {
            return result;
        }
        //删除小品类对应的指标权重，然后在插入。
        //1.找出codes对应的模块
        Map<String, Set<String>> codesModeMap = new HashMap<>();
        Set<String> modes = new HashSet<>();
        for(PerformanceIndicatorWeightUpdateDto dto : list) {
            codesModeMap.put(dto.getCategoryCodes(), new HashSet<String>());
            for(Map.Entry<String, String> entry : dto.getIndicatorWeightData().entrySet()) {
                String mode = entry.getKey().split("_")[0];
                codesModeMap.get(dto.getCategoryCodes()).add(mode);
                modes.add(mode);
            }
        }
        //2.查询指标数据
        List<PerformanceIndicator> piList = getPerformanceIndicatorByDimensions(modes);
        Map<String, List<Long>> piModeIdMap = new HashMap<>();
        piList.forEach(obj -> {
            if(piModeIdMap.containsKey(obj.getDimension())) {
                piModeIdMap.get(obj.getDimension()).add(obj.getId());
            } else {
                List<Long> ids = new ArrayList<>();
                ids.add(obj.getId());
                piModeIdMap.put(obj.getDimension(), ids);
            }
        });
        String delSql = getDelWeightSql(codesModeMap, piModeIdMap);
        //查询之前数据的审核状态
        String sql = delSql.replace("DELETE", "SELECT DISTINCT APPROVESTATUS, APPROVESTATUSD , APPROVESTATUSC ");
        List<PerformanceIndicatorWeight> performanceIndicatorWeightList = getJDBCTemplate().query(sql, new BeanPropertyRowMapper<PerformanceIndicatorWeight>(PerformanceIndicatorWeight.class));
        PerformanceIndicatorWeight oldWeight = null;
        if(! CollectionUtils.isEmpty(performanceIndicatorWeightList)) {
            oldWeight = performanceIndicatorWeightList.get(0);
        }
        //3.删除权重数据。
        getJDBCTemplate().update(delSql);
        //4.插入权重数据
        insertWeight(list, oldWeight);
        result = new Result();
        result.setE(CommonConst.ResponseCode.SUCCESS.getCode());
        result.setMsg("保存成功");
        return result;
    }

    /**
     * 插入权重数据
     * @param list
     */
    private void insertWeight(List<PerformanceIndicatorWeightUpdateDto> list, PerformanceIndicatorWeight oldWeight) {
        List<PerformanceIndicatorWeight> piwList = new ArrayList<>();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy");
        Integer year = Integer.valueOf(sdf.format(new Date()));
        User user = SecurityUtils.getCurrentUser();
        List<String> roleUids = userService.getUserRole(user).stream().map(obj->obj.getUid()).collect(Collectors.toList());
        list.forEach(dto -> {
            for(Map.Entry<String, String> entry : dto.getIndicatorWeightData().entrySet()) {
                PerformanceIndicatorWeight weight = new PerformanceIndicatorWeight();
                weight.setYear(year);
                weight.setCodes(dto.getCategoryCodes());
                Long indicatorId = Long.valueOf(entry.getKey().split("_")[1]);
                weight.setIndicatorId(indicatorId);
                weight.setIndicatorCode(performanceIndicatorService.get(indicatorId).getIndicatorCode());
                weight.setWeight(entry.getValue());
                if(oldWeight != null) {
                    weight.setApproveStatus(oldWeight.getApproveStatus());
                    weight.setApproveStatusC(oldWeight.getApproveStatusC());
                    weight.setApproveStatusD(oldWeight.getApproveStatusD());
                }
                if(roleUids.contains(Constants.ROLE_TQC)||roleUids.contains(Constants.ROLE_TQC_TECHNICAL_MANAGER)){
                    weight.setApproveStatus(CommonConst.ApproveStatus.SUBMIT.getCode());
                } else if(roleUids.contains(Constants.ROLE_BUYER)){
                    weight.setApproveStatusD(CommonConst.ApproveStatus.SUBMIT.getCode());
                } else {
                    weight.setApproveStatusC(CommonConst.ApproveStatus.SUBMIT.getCode());
                }
                weight.setCreatedBy(SecurityUtils.getCurrentUser().getIdString());
                weight.setCreatedOn(new Date());
                weight.setModifiedBy(weight.getCreatedBy());
                weight.setModifiedOn(weight.getModifiedOn());
                piwList.add(weight);
            }
        });
        this.batchUpdate(piwList);
    }

    /**
     *
     * @param codesModeMap 小品类对应mode的关系
     * @param piModeIdMap mode对应指标id的关系
     * @return
     */
    private String getDelWeightSql(Map<String, Set<String>> codesModeMap, Map<String, List<Long>> piModeIdMap) {
        StringBuilder sql = new StringBuilder();
        sql.append("DELETE FROM PERF_INDICATOR_WEIGHT WHERE ");
        int i = 0;
        for(Map.Entry<String, Set<String>> entry : codesModeMap.entrySet()) {
            sql.append("(CODES='").append(entry.getKey())
                    .append("' AND INDICATORID IN (");
            List<Long> piIds = new ArrayList<>();
            entry.getValue().forEach(mode -> piIds.addAll(piModeIdMap.get(mode)));
            StringJoiner stringJoiner = new StringJoiner(",");
            piIds.forEach(piId -> stringJoiner.add(piId.toString()));
            sql.append(stringJoiner.toString()).append("))");
            if(i != codesModeMap.size()-1) {
                sql.append(" OR ");
            }
            i+=1;
        }
        return sql.toString();
    }

    /**
     * 校验权重数据
     * @param list
     * @return
     */
    private Result checkIndicatorWeightData(List<PerformanceIndicatorWeightUpdateDto> list) {
        for(PerformanceIndicatorWeightUpdateDto dto : list) {
            Map<String, Long> erightValues = new HashMap<>();
            for(Map.Entry<String, String> entry : dto.getIndicatorWeightData().entrySet()) {
                String model = entry.getKey().split("_")[0];
                Long textValue = 0l;
                if(StringUtils.isNotBlank(entry.getValue())) {
                    textValue = Long.valueOf(entry.getValue());
                }
                if(erightValues.containsKey(model)) {
                    erightValues.put(model, erightValues.get(model)+textValue);
                } else {
                    erightValues.put(model, textValue);
                }
            }
            for(Map.Entry<String, Long> entry : erightValues.entrySet()) {
                if(entry.getValue() != 100l) {
                    Result result = new Result();
                    result.setE(CommonConst.ResponseCode.FAIL.getCode());
                    result.setMsg("小品类【"+dto.getCategoryNames()+"】对应的【"+CommonConst.Dimension.getDescByCode(entry.getKey())+"】权重分值总和不等于100");
                    return result;
                }
            }
        }
        return null;
    }

    /**
     * 判断当前登录人是否有CM、CD权限
     * @return
     */
    private boolean isCdCmRole(String username) {
        boolean isCdCm = userUserRoleRelService.isRole(username,
                new ArrayList<String>(){
                    {
                        add(Constants.ROLE_CD);
                        add(Constants.ROLE_CM);
                    }
                });
        return isCdCm;
    }

    @Override
    public SearchPageData<List<PerformanceIndicatorWeightSearchDto>> search(CategoryDto categoryDto, PagingSorting pagingSorting) {
        User user = SecurityUtils.getCurrentUser();
        //如果当前是提交审核的请求，则查看提交审核人员的数据
        if(StringUtils.isNotBlank(categoryDto.getSubmitter())) {
            user = userService.getByUsername(categoryDto.getSubmitter());
        }
        //判断当前是否为CdCm角色
        boolean isCdCmRole = isCdCmRole(user.getUsername());
        //当前人所负责的小品类列表
        List<String> codesList = null;
        //获取当前人所负责的模块
        Set<String> dimensions = null;
        //当前人负责小品类code映射关系。Map<小品类code，PerformanceCategorySRater>
        Map<String, PerformanceCategorySRater> codesUserMap = new HashMap<>();
        if(! isCdCmRole) {
            //非cdcm角色
            List<PerformanceCategorySRater> pcsrList = searchPcsrList(user.getId());
            if(! CollectionUtils.isEmpty(pcsrList)) {
                pcsrList.forEach(obj -> codesUserMap.put(obj.getCodes(), obj));
            }
            if(! CollectionUtils.isEmpty(pcsrList)) {
                codesList = pcsrList.stream().map(obj -> obj.getCodes()).collect(Collectors.toList());
                dimensions = getDimensions(user, pcsrList);
            }
        } else {
            StringBuilder sql = new StringBuilder("SELECT UURR2.CATEGORYSCODE codeS FROM USER u2");
            sql.append(" INNER JOIN USER_USER_ROLE_REL uurr2 ON u2.USERNAME  = uurr2.USERID  AND UURR2.DELETED = 0")
                    .append(" WHERE u2.ID = ").append(user.getId()).append(" AND uurr2.USERROLEID IN ('ROLE_CM','ROLE_CD')");
            codesList = getJDBCTemplate().queryForList(sql.toString(), String.class);
            sql.insert(0, "SELECT * FROM PERF_INDICATOR_WEIGHT T WHERE T.CODES IN (");
            sql.append(")");
            List<PerformanceCategorySRater> pcsrList = getJDBCTemplate().query(sql.toString(), new BeanPropertyRowMapper<PerformanceCategorySRater>(PerformanceCategorySRater.class));
            if(! CollectionUtils.isEmpty(pcsrList)) {
                pcsrList.forEach(obj -> codesUserMap.put(obj.getCodes(), obj));
            }
            dimensions = new HashSet<>(4);
            dimensions.add(CommonConst.Dimension.T.getCode());
            dimensions.add(CommonConst.Dimension.Q.getCode());
            dimensions.add(CommonConst.Dimension.D.getCode());
            dimensions.add(CommonConst.Dimension.C.getCode());
        }
        if(CollectionUtils.isEmpty(codesList)) {
            return emptyData();
        }
        //分页查询出所有的品类
        String sql = getSearchSql(categoryDto, codesList);
        pagingSorting.setSort("CL.ID");
        SearchPageData<CategoryBean> pageData = baseSearchService.queryPageData(sql,
                ImmutableList.builder().build(),
                CommonValidator.validatePagingSorting(pagingSorting),
                CategoryBean.class);
        //没有查询到数据直接返回
        if(CollectionUtils.isEmpty(pageData.getData())) {
            return emptyData();
        }
        //根据当前页的小品列codes查询出对应的权重列表
        List<PerformanceIndicatorWeight> weightList = queryWeightListByCodes(pageData.getData().stream().map(obj -> obj.getCategorySCodes()).collect(Collectors.toList()));
        //根据dimensions获取对应的指标
        List<PerformanceIndicator> performanceIndicatorList = getPerformanceIndicatorByDimensions(dimensions);
        //拼接动态列
        SearchPageData<List<PerformanceIndicatorWeightSearchDto>> page = splicingCol(user, isCdCmRole, codesUserMap, pageData, weightList, performanceIndicatorList);
        return page;
    }

    /**
     * 拼接动态列
     * @param isCdCmRole
     * @param codesUserMap
     * @param pageData
     * @param weightList
     * @param performanceIndicatorList
     * @return
     */
    private SearchPageData<List<PerformanceIndicatorWeightSearchDto>> splicingCol(User user, boolean isCdCmRole, Map<String, PerformanceCategorySRater> codesUserMap, SearchPageData<CategoryBean> pageData, List<PerformanceIndicatorWeight> weightList, List<PerformanceIndicator> performanceIndicatorList) {
        //拼接表头
        List<PerformanceIndicatorWeightSearchDto> tableHeaders = splicingTableHeaders(performanceIndicatorList);
        //拼接数据
        List<List<PerformanceIndicatorWeightSearchDto>> tableDatas = splicingTableDatas(user, isCdCmRole, codesUserMap, tableHeaders, pageData, weightList, performanceIndicatorList);
        SearchPageData<List<PerformanceIndicatorWeightSearchDto>> page = new SearchPageData<>();
        page.setE(pageData.getE());
        page.setPagination(pageData.getPagination());
        page.setTotal(pageData.getTotal());
        page.setData(tableDatas);
        page.setResult(tableHeaders);
        page.setMsg(pageData.getMsg());
        return page;
    }

    /**
     * 拼接表的数据
     * @param isCdCmRole
     * @param pageData
     * @param weightList
     * @param performanceIndicatorList
     * @return
     */
    private List<List<PerformanceIndicatorWeightSearchDto>> splicingTableDatas(User user, boolean isCdCmRole, Map<String, PerformanceCategorySRater> codesUserMap, List<PerformanceIndicatorWeightSearchDto> tableHeaders, SearchPageData<CategoryBean> pageData, List<PerformanceIndicatorWeight> weightList, List<PerformanceIndicator> performanceIndicatorList) {
        //把weightList转成map，codes+indicatorId为key
        Map<String, PerformanceIndicatorWeight> weightMap = new HashMap<>();
        weightList.forEach(obj -> {
            weightMap.put(obj.getCodes()+obj.getIndicatorId(), obj);
        });
        //拼接数据
        List<List<PerformanceIndicatorWeightSearchDto>> datas = new ArrayList<>(pageData.getData().size());
        Map<String, String> codeDimensionMap = getCodeDimensions(user.getId());
        pageData.getData().forEach(categoryBean -> {
            List<PerformanceIndicatorWeightSearchDto> data = new ArrayList<>(performanceIndicatorList.size()+tableHeaders.size());
            //添加大分类值
            PerformanceIndicatorWeightSearchDto dto = new PerformanceIndicatorWeightSearchDto();
            dto.setKey(tableHeaders.get(0).getKey());
            dto.setViewText(categoryBean.getCategoryLName());
            data.add(dto);
            //添加中分类值
            dto = new PerformanceIndicatorWeightSearchDto();
            dto.setKey(tableHeaders.get(1).getKey());
            dto.setViewText(categoryBean.getCategoryMName());
            data.add(dto);
            //添加小分类值
            dto = new PerformanceIndicatorWeightSearchDto();
            dto.setKey(tableHeaders.get(2).getKey());
            dto.setViewText(categoryBean.getCategorySName());
            data.add(dto);
            //添加小品类code
            dto = new PerformanceIndicatorWeightSearchDto();
            dto.setKey(tableHeaders.get(3).getKey());
            dto.setViewText(categoryBean.getCategorySCodes());
            data.add(dto);
            //添加审核状态
            PerformanceIndicatorWeightSearchDto approveStatusDto = new PerformanceIndicatorWeightSearchDto();
            approveStatusDto.setKey(tableHeaders.get(4).getKey());
            data.add(approveStatusDto);
            //添加【是否可以编辑】
            dto = new PerformanceIndicatorWeightSearchDto();
            dto.setKey(tableHeaders.get(5).getKey());
            dto.setViewText(codeDimensionMap.containsKey(categoryBean.getCategorySCodes())?"Y":"N");
            data.add(dto);
            //添加【可以编辑的维度】
            dto = new PerformanceIndicatorWeightSearchDto();
            dto.setKey(tableHeaders.get(6).getKey());
            dto.setViewText(codeDimensionMap.get(categoryBean.getCategorySCodes()));
            data.add(dto);
            //添加动态列的值
            for(int i=0; i<performanceIndicatorList.size(); i++) {
                PerformanceIndicator performanceIndicator = performanceIndicatorList.get(i);
                dto = new PerformanceIndicatorWeightSearchDto();
                dto.setKey(performanceIndicator.getDimension()+"_"+performanceIndicator.getIdString());
                PerformanceCategorySRater pcsr = codesUserMap.get(categoryBean.getCategorySCodes());
                boolean isEnable = false;
                if(pcsr != null) {
                    if(CommonConst.Dimension.T.getCode().equals(performanceIndicator.getDimension())) {
                        if(user.getId().equals(pcsr.getTraterUserId())) {
                            isEnable = true;
                        }
                    }
                    if(CommonConst.Dimension.Q.getCode().equals(performanceIndicator.getDimension())) {
                        if(user.getId().equals(pcsr.getQraterUserId())) {
                            isEnable = true;
                        }
                    }
                    if(CommonConst.Dimension.D.getCode().equals(performanceIndicator.getDimension())) {
                        if(user.getId().equals(pcsr.getDraterUserId())) {
                            isEnable = true;
                        }
                    }
                    if(CommonConst.Dimension.C.getCode().equals(performanceIndicator.getDimension())) {
                        if(user.getId().equals(pcsr.getCraterUserId())) {
                            isEnable = true;
                        }
                    }
                }
                if(isCdCmRole || isEnable) {
                    //如果可编辑，到权重列表获取值
                    PerformanceIndicatorWeight performanceIndicatorWeight = weightMap.get(categoryBean.getCategorySCodes()+performanceIndicator.getIdString());
                    if(performanceIndicatorWeight == null || performanceIndicatorWeight.getWeight() == null) {
                        dto.setViewText("0");
                    } else {
                        dto.setViewText(performanceIndicatorWeight.getWeight());
                        String approveStatus = getApproveStatus(isCdCmRole, performanceIndicatorWeight, performanceIndicator);
                        approveStatusDto.setViewText(CommonConst.ApproveStatus.getDescByCode(approveStatus));
                    }
                } else {
                    //如果不可编辑，设置值为-
                    dto.setViewText("-");
                }
                data.add(dto);
            }
            datas.add(data);
        });
        return datas;
    }

    /**
     * 返回用户负责品类的维度
     * @param userId
     * @return Map<小品类, 维度(多个逗号分开)>
     */
    private Map<String, String> getCodeDimensions(Long userId) {
        Map<String, String> map = new HashMap<>();
        List<PerformanceCategorySRater> pcsrList = searchPcsrList(userId);
        if(CollectionUtils.isEmpty(pcsrList)) {
            return map;
        }
        pcsrList.forEach(obj -> {
            StringJoiner sj = new StringJoiner(",");
            if(userId.equals(obj.getTraterUserId())) {
                sj.add(CommonConst.Dimension.T.getCode());
            }
            if(userId.equals(obj.getQraterUserId())) {
                sj.add(CommonConst.Dimension.Q.getCode());
            }
            if(userId.equals(obj.getDraterUserId())) {
                sj.add(CommonConst.Dimension.D.getCode());
            }
            if(userId.equals(obj.getCraterUserId())) {
                sj.add(CommonConst.Dimension.C.getCode());
            }
            map.put(obj.getCodes(), sj.toString());
        });
        return map;
    }

    private void addApproveStatus(Set<String> set, String approveStatus) {
        if(approveStatus != null)
            set.add(approveStatus);
    }

    /**
     * 获取审核状态
     * @param isCdCm
     * @param weight
     * @param indicator
     * @return
     */
    private String getApproveStatus(boolean isCdCm, PerformanceIndicatorWeight weight, PerformanceIndicator indicator) {
        Set<String> approveSet = new HashSet<>();
        if(isCdCm) {
            addApproveStatus(approveSet, weight.getApproveStatus());
            addApproveStatus(approveSet, weight.getApproveStatusD());
            addApproveStatus(approveSet, weight.getApproveStatusC());
            return getApprove(approveSet);
        } else {
            if(CommonConst.Dimension.T.getCode().equals(indicator.getDimension()) || CommonConst.Dimension.Q.getCode().equals(indicator.getDimension())) {
                addApproveStatus(approveSet, weight.getApproveStatus());
            } else if(CommonConst.Dimension.D.getCode().equals(indicator.getDimension())) {
                addApproveStatus(approveSet, weight.getApproveStatusD());
            } else if(CommonConst.Dimension.C.getCode().equals(indicator.getDimension())) {
                addApproveStatus(approveSet, weight.getApproveStatusC());
            }
            return getApprove(approveSet);
        }
    }

    private String getApprove(Set<String> approveSet) {
        if(approveSet.size() == 0) {
            return null;
        }
        if(approveSet.size() == 1) {
            return approveSet.iterator().next();
        }
        //CMCD可能包含多个状态
        if(approveSet.contains(CommonConst.ApproveStatus.APPROVING.getCode()))
            return CommonConst.ApproveStatus.APPROVING.getCode();
        if(approveSet.contains(CommonConst.ApproveStatus.REJECT.getCode()))
            return CommonConst.ApproveStatus.REJECT.getCode();
        return CommonConst.ApproveStatus.SUBMIT.getCode();
    }

    /**
     * 拼接表头
     * @param performanceIndicatorList
     * @return
     */
    private List<PerformanceIndicatorWeightSearchDto> splicingTableHeaders(List<PerformanceIndicator> performanceIndicatorList) {
        List<PerformanceIndicatorWeightSearchDto> mainHearders = getMainTableHeaders();
        List<PerformanceIndicatorWeightSearchDto> tableHearders = new ArrayList<>(performanceIndicatorList.size()+mainHearders.size());
        tableHearders.addAll(mainHearders);
        for(int i=0; i<performanceIndicatorList.size(); i++) {
            PerformanceIndicator performanceIndicator = performanceIndicatorList.get(i);
            PerformanceIndicatorWeightSearchDto dto = new PerformanceIndicatorWeightSearchDto();
            dto.setKey(performanceIndicator.getDimension()+"_"+performanceIndicator.getIdString());
            dto.setViewText(performanceIndicator.getName());
            tableHearders.add(dto);
        }
        return tableHearders;
    }

    /**
     * 根据dimensions获取对应的指标
     * @param dimensions
     * @return
     */
    private List<PerformanceIndicator> getPerformanceIndicatorByDimensions(Set<String> dimensions) {
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT * FROM PERF_INDICATOR")
                .append(" WHERE DIMENSION IN (");
        dimensions.forEach(dimension -> {
            sql.append("'").append(dimension).append("',");
        });
        sql.replace(sql.length()-1, sql.length(), ")");
        sql.append(" AND ISDEL = '").append(CommonConst.DeleteFlag.N.getCode()).append("'");
        sql.append(" AND ISSCOREITEM = '").append(CommonConst.IsScoreItemFlag.N.getCode()).append("'");
        sql.append(" ORDER BY DIMENSION DESC,NAME ASC ");
        List<PerformanceIndicator> list = getJDBCTemplate().query(sql.toString(), new BeanPropertyRowMapper<PerformanceIndicator>(PerformanceIndicator.class));
        return list;
    }

    /**
     * 获取当前登录人所负责的模块
     * @param user
     * @param pcsrList
     * @return
     */
    private Set<String> getDimensions(User user, List<PerformanceCategorySRater> pcsrList) {
        Set<String> dimensions = new HashSet<>();
        pcsrList.forEach(pcsr -> {
            if(user.getId().equals(pcsr.getTraterUserId())) {
                dimensions.add(CommonConst.Dimension.T.getCode());
            }
            if(user.getId().equals(pcsr.getQraterUserId())) {
                dimensions.add(CommonConst.Dimension.Q.getCode());
            }
            if(user.getId().equals(pcsr.getDraterUserId())) {
                dimensions.add(CommonConst.Dimension.D.getCode());
            }
            if(user.getId().equals(pcsr.getCraterUserId())) {
                dimensions.add(CommonConst.Dimension.C.getCode());
            }
        });
        return dimensions;
    }

    /**
     * 根据当前页的小品列codes查询出对应的权重列表
     * @param categorySCodesList
     * @return
     */
    private List<PerformanceIndicatorWeight> queryWeightListByCodes(List<String> categorySCodesList) {
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT PIW.ID, PIW.CODES, PIW.INDICATORID, PIW.WEIGHT, PIW.APPROVESTATUS, PIW.APPROVESTATUSD, PIW.APPROVESTATUSC FROM PERF_INDICATOR_WEIGHT PIW")
           .append(" JOIN CATEGORYS C ON PIW.CODES = C.CODES")
           .append(" WHERE C.CODES IN (");
        categorySCodesList.forEach(codes -> {
            sql.append("'").append(codes).append("',");
        });
        sql.replace(sql.length()-1, sql.length(), ")");
        List<PerformanceIndicatorWeight> list = getJDBCTemplate().query(sql.toString(), new BeanPropertyRowMapper<PerformanceIndicatorWeight>(PerformanceIndicatorWeight.class));
        return list;
    }

    /**
     * 返回空数据：只返回大品类、中品类、小品类表头
     * @return
     */
    private SearchPageData<List<PerformanceIndicatorWeightSearchDto>> emptyData() {
        SearchPageData<List<PerformanceIndicatorWeightSearchDto>> page = new SearchPageData();
        List<PerformanceIndicatorWeightSearchDto> list = getMainTableHeaders();
        page.setResult(list);
        return page;
    }

    /**
     * 获取主表头，包含（大品类、中品类、小品类）
     * @return
     */
    private List<PerformanceIndicatorWeightSearchDto> getMainTableHeaders() {
        List<PerformanceIndicatorWeightSearchDto> list = new ArrayList<>(7);
        PerformanceIndicatorWeightSearchDto dto = new PerformanceIndicatorWeightSearchDto();
        dto.setKey("categoryL");
        dto.setViewText("大品类");
        list.add(dto);
        dto = new PerformanceIndicatorWeightSearchDto();
        dto.setKey("categoryM");
        dto.setViewText("中品类");
        list.add(dto);
        dto = new PerformanceIndicatorWeightSearchDto();
        dto.setKey("categoryS");
        dto.setViewText("小品类");
        list.add(dto);
        dto = new PerformanceIndicatorWeightSearchDto();
        dto.setKey("categorySCode");
        dto.setViewText("小品类code");
        list.add(dto);
        dto = new PerformanceIndicatorWeightSearchDto();
        dto.setKey("weightApproveStatus");
        dto.setViewText("审核状态");
        list.add(dto);
        dto = new PerformanceIndicatorWeightSearchDto();
        dto.setKey("isEdit");
        dto.setViewText("是否可以编辑");
        list.add(dto);
        dto = new PerformanceIndicatorWeightSearchDto();
        dto.setKey("editDimensions");
        dto.setViewText("可编辑的维度");
        list.add(dto);
        return list;
    }

    /**
     * 分页查询权重列表（这里只包含大品类、中品类、小品类）
     * @param categoryDto
     * @param categorySCodesList
     * @return
     */
    private String getSearchSql(CategoryDto categoryDto, List<String> categorySCodesList) {
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT CL.NAMEL categoryLName, CM.NAMEM categoryMName, CS.NAMES categorySName, CS.CODES categorySCodes FROM CATEGORYL CL")
           .append(" JOIN CATEGORYM CM ON CL.CODEL = CM.PARENTCODEL")
           .append(" JOIN CATEGORYS CS ON CM.CODEM = CS.PARENTCODEM ")
           .append(" WHERE CS.CODES IN (");
        categorySCodesList.forEach(codes -> {
            sql.append("'").append(codes).append("',");
        });
        sql.replace(sql.length()-1, sql.length(), ")");
        if(StringUtils.isNotBlank(categoryDto.getCategoryLCodes())) {
            sql.append(" AND CL.CODEL = '").append(categoryDto.getCategoryLCodes()).append("'");
        }
        if(StringUtils.isNotBlank(categoryDto.getCategoryMCodes())) {
            sql.append(" AND CM.CODEM = '").append(categoryDto.getCategoryMCodes()).append("'");
        }
        if(StringUtils.isNotBlank(categoryDto.getCategorySCodes())) {
            sql.append(" AND CS.CODES = '").append(categoryDto.getCategorySCodes()).append("'");
        }
        return sql.toString();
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

}
