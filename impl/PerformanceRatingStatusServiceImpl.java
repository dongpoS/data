package sap.coe.networkspendmgt.services.impl;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import sap.coe.networkspendmgt.Constants;
import sap.coe.networkspendmgt.bean.RatingTaskBean;
import sap.coe.networkspendmgt.constant.CommonConst;
import sap.coe.networkspendmgt.cron.PerformanceProcess;
import sap.coe.networkspendmgt.next.dto.PerformanceIndicatorDto.PerformanceRatingApproveDto;
import sap.coe.networkspendmgt.next.dto.RatingYearMonthDto;
import sap.coe.networkspendmgt.next.dto.Result;
import sap.coe.networkspendmgt.next.security.SecurityUtils;
import sap.coe.networkspendmgt.next.validator.constant.PerformanceIndicatorTaskConstant;
import sap.coe.networkspendmgt.services.*;
import sap.coe.networkspendmgt.services.model.*;
import sap.coe.networkspendmgt.services.model.base.batchRule.IndicatorRuleGenerator;
import sap.coe.networkspendmgt.services.portal.PortalService;
import sap.coe.networkspendmgt.services.portal.bean.SubmitFlowReq;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
public class PerformanceRatingStatusServiceImpl implements PerformanceRatingStatusService {
    @Autowired
    private PerformanceIndicatorService performanceIndicatorService;
    @Autowired
    private PortalService portalService;
    @Autowired
    private PerformanceApproveService approveService;
    @Autowired
    private UserService userService;
    @Autowired
    private PerformanceIndicatorTaskStatusByPeopleService performanceIndicatorTaskStatusByPeopleService;
    @Autowired
    private PerformanceProcess performanceProcess;
    @Autowired
    private UserUserRoleRelService userUserRoleRelService;
    @Autowired
    private PerformanceRatingStatusTService performanceRatingStatusTService;
    @Autowired
    private PerformanceRatingStatusQService performanceRatingStatusQService;
    @Autowired
    private PerformanceRatingStatusDService performanceRatingStatusDService;
    @Autowired
    private PerformanceRatingStatusCService performanceRatingStatusCService;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Value("${portal.url.ratingView}")
    private String urlRatingView;

    @Override
    public RatingYearMonthDto ratingYearMonth() {
        RatingYearMonthDto dto = new RatingYearMonthDto();
        String batch = IndicatorRuleGenerator.batchGenerateByCurrent(new PerformanceRatingStatusT());
        Integer year = getYearByBatch(batch);
        Integer month= getMonthByBatch(batch);
        dto.setYearT(year);
        dto.setMonthT(month);

        batch = IndicatorRuleGenerator.batchGenerateByCurrent(new PerformanceRatingStatusQ());
        year = getYearByBatch(batch);
        month= getMonthByBatch(batch);
        dto.setYearQ(year);
        dto.setMonthQ(month);

        batch = IndicatorRuleGenerator.batchGenerateByCurrent(new PerformanceRatingStatusD());
        year = getYearByBatch(batch);
        month= getMonthByBatch(batch);
        dto.setYearD(year);
        dto.setMonthD(month);

        batch = IndicatorRuleGenerator.batchGenerateByCurrent(new PerformanceRatingStatusC());
        year = getYearByBatch(batch);
        month= getMonthByBatch(batch);
        dto.setYearC(year);
        dto.setMonthC(month);
        return dto;
    }

//    @Override
//    public Result getApproveStatus(PerformanceIndicatorThresholdHeaderDetailsDto dto) {
//        Long userId = Long.valueOf(dto.getUserDto().getUserId());
//        User user = new User();
//        user.setId(userId);
//        user.setUsername(dto.getUserDto().getUserName());
//        List<RatingTaskBean> taskList = getLastRatingTasks(user);
//        Result result = new Result();
//        result.setE(0);
//        if(CollectionUtils.isEmpty(taskList)) {
//            return result;
//        }
//        Set<String> set = taskList.stream().map(obj->obj.getS()).collect(Collectors.toSet());
//        if(set.size() == 1) {
//            String status = set.iterator().next();
//            if(String.valueOf(PerformanceIndicatorTaskConstant.getApproval()).equals(status)) {
//                result.setData(CommonConst.ApproveStatus.APPROVED.getMsg());
//            } else if(String.valueOf(PerformanceIndicatorTaskConstant.getApprove()).equals(status)) {
//                result.setData(CommonConst.ApproveStatus.APPROVING.getMsg());
//            } else if(String.valueOf(PerformanceIndicatorTaskConstant.getRebut()).equals(status)) {
//                result.setData(CommonConst.ApproveStatus.REJECT.getMsg());
//            } else {
//                result.setData(CommonConst.ApproveStatus.SUBMIT.getMsg());
//            }
//        } else {
//            if(set.contains(String.valueOf(PerformanceIndicatorTaskConstant.getRebut()))) {
//                result.setData(CommonConst.ApproveStatus.REJECT.getMsg());
//            } else if(set.contains(String.valueOf(PerformanceIndicatorTaskConstant.getApprove()))) {
//                result.setData(CommonConst.ApproveStatus.APPROVING.getMsg());
//            } else {
//                result.setData(CommonConst.ApproveStatus.SUBMIT.getMsg());
//            }
//        }
//        return result;
//    }


    @Override
    public Result getApproveStatus(PerformanceRatingApproveDto dto) {
        PerformanceIndicatorPeopleTask task = performanceIndicatorTaskStatusByPeopleService.get(dto.getId());
        return Result.success(task.getStatus());
    }

    @Override
    public Result cmApprove(PerformanceRatingApproveDto dto) {
        User user = SecurityUtils.getCurrentUser();
        //获取当前用户最新评分的task
        List<RatingTaskBean> taskList = getRatingTasks(dto);
        //检查，必须要所有子标都打完评分
        Result checkResult = checkCmApprove(user.getId(), taskList);
        if(checkResult != null && checkResult.getCode() != 0) {
            return checkResult;
        }
        //获取请求内容
        SubmitFlowReq submitFlowReq = getSubmitFlowReq(taskList);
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
            log.error("定性评分提交CM审核异常，当前提交人：{}", SecurityUtils.getCurrentUser().getUsername(), e);
        }
        if(StringUtils.isEmpty(portalFlowNo)) {
            Result result = new Result();
            result.setE(1);
            result.setMsg("提交CM审核Portal异常");
            return result;
        }
        //保存到PerformanceApprove表
        PerformanceApprove performanceApprove = getPerformanceApprove(submitFlowReq.getAriabaFlowNo(), portalFlowNo, taskList);
        approveService.save(performanceApprove);
        //更新审核状态为审核中
        updateApproveStatus(taskList, user.getId(), CommonConst.ApproveStatus.APPROVING.getCode());
        //返回结果
        Result result = new Result();
        result.setE(0);
        result.setMsg("提交CM审核成功");
        return result;
    }

    /**
     * 获取RatingTaskBean
     * @param dto
     * @return
     */
    private List<RatingTaskBean> getRatingTasks(PerformanceRatingApproveDto dto) {
        List<RatingTaskBean> list = new ArrayList<>(1);
        PerformanceIndicatorPeopleTask task = performanceIndicatorTaskStatusByPeopleService.get(dto.getId());
        RatingTaskBean ratingTaskBean = new RatingTaskBean();
        ratingTaskBean.setId(task.getId());
        ratingTaskBean.setY(task.getYear().toString());
        String month = task.getMonth().toString();
        if(month.length() < 2) {
            month = "0"+month;
        }
        ratingTaskBean.setM(month);
        ratingTaskBean.setD(task.getDimension());
        ratingTaskBean.setS(task.getStatus());
        list.add(ratingTaskBean);
        return list;
    }

    /**
     * 获取当前用户最新评分的task
     * @return
     */
    @Deprecated
    private List<RatingTaskBean> getLastRatingTasks(User user) {
        List<RatingTaskBean> taskList = new ArrayList<>();
        List<String> roleUids = userService.getUserRole(user).stream().map(obj->obj.getUid()).collect(Collectors.toList());
        if(roleUids.contains(Constants.ROLE_TQC)||roleUids.contains(Constants.ROLE_TQC_TECHNICAL_MANAGER)){
            String batchT = IndicatorRuleGenerator.batchGenerateByCurrent(new PerformanceRatingStatusT());
            Integer year = getYearByBatch(batchT);
            Integer month = getMonthByBatch(batchT);
            List<RatingTaskBean> taskListT = getLastRatingTasks(user, year, month, CommonConst.Dimension.T.getCode());
            taskList.addAll(taskListT);
            String batchQ = IndicatorRuleGenerator.batchGenerateByCurrent(new PerformanceRatingStatusQ());
            year = getYearByBatch(batchQ);
            month = getMonthByBatch(batchQ);
            List<RatingTaskBean> taskListQ = getLastRatingTasks(user, year, month, CommonConst.Dimension.Q.getCode());
            taskList.addAll(taskListQ);
        }
        if(roleUids.contains(Constants.ROLE_BUYER)){
            String batchD = IndicatorRuleGenerator.batchGenerateByCurrent(new PerformanceRatingStatusD());
            Integer year = getYearByBatch(batchD);
            Integer month = getMonthByBatch(batchD);
            List<RatingTaskBean> taskListD = getLastRatingTasks(user, year, month, CommonConst.Dimension.D.getCode());
            taskList.addAll(taskListD);
        }
        if(roleUids.contains(Constants.ROLE_SOURCING)) {
            String batchC = IndicatorRuleGenerator.batchGenerateByCurrent(new PerformanceRatingStatusC());
            Integer year = getYearByBatch(batchC);
            Integer month = getMonthByBatch(batchC);
            List<RatingTaskBean> taskListC = getLastRatingTasks(user, year, month, CommonConst.Dimension.C.getCode());
            taskList.addAll(taskListC);
        }
        return taskList;
    }

    private Integer getYearByBatch(String batch) {
        return Integer.valueOf(batch.substring(1, 5));
    }

    private Integer getMonthByBatch(String batch) {
        return Integer.valueOf(batch.substring(5));
    }

    private List<RatingTaskBean> getLastRatingTasks(User user, Integer year, Integer month, String dimension) {
        List<PerformanceIndicatorPeopleTask> tasks = performanceIndicatorTaskStatusByPeopleService.getAllByAttributes("\"YEAR\" = ? AND \"MONTH\" = ? AND USERID = ? AND DIMENSION = ?",
                year, month, user.getId(), dimension);
        List<RatingTaskBean> taskList = tasks.stream().map(task -> {
            RatingTaskBean bean = new RatingTaskBean();
            bean.setY(task.getYear().toString());
            String m = task.getMonth().toString();
            if(m.length() < 2)
                m = "0"+m;
            bean.setM(m);
            bean.setD(task.getDimension());
            bean.setS(task.getStatus());
            return bean;
        }).collect(Collectors.toList());
        return taskList;
    }

    /**
     * 检查，必须要所有子标都打完评分
     * @param userId
     * @param taskList
     * @return
     */
    private Result checkCmApprove(Long userId, List<RatingTaskBean> taskList) {
        for(RatingTaskBean task : taskList) {
            Integer indicatorCnt = Integer.valueOf(performanceIndicatorService.getCount("isDel = ? AND DIMENSION = ? AND \"TYPE\" = 'Qualitative' ", CommonConst.DeleteFlag.N.getCode(), task.getD()));
            String batch = task.getD()+task.getY()+task.getM();
            String manufactureCodesCntSql = getManufactureCodesCntSql(task, userId);
            Integer manufactureCodesCnt = jdbcTemplate.queryForObject(manufactureCodesCntSql, Integer.class);
            String manufactureCodesInSql = manufactureCodesCntSql.replace("count(DISTINCT pbs.MANUFACTURERCODE, pbs.CODES)", "DISTINCT pbs.MANUFACTURERCODE, pbs.CODES");
            String ratingCntSql = "SELECT count(1) FROM PERF_RATING_STATUS_"+task.getD()+" WHERE BATCH = ? AND (APPROVESTATUS = ? OR SCORE = 0) AND (MANUFACTURERCODE, CODES) IN("+manufactureCodesInSql+")";
            Integer ratingCnt = jdbcTemplate.queryForObject(ratingCntSql, Integer.class, batch, CommonConst.ApproveStatus.SUBMIT.getCode());
            Integer total = indicatorCnt*manufactureCodesCnt;
            if(ratingCnt < total) {
                Result result = new Result();
                result.setCode(1);
                result.setMsg("请将所有评分打完再提交CM审批.");
                return result;
            }
            //验证附件是否上传
            ratingCntSql = ratingCntSql + " AND SCORE != 0 AND ATTACHMENT IS NULL ";
            ratingCnt = jdbcTemplate.queryForObject(ratingCntSql, Integer.class, batch, CommonConst.ApproveStatus.SUBMIT.getCode());
            if(ratingCnt > 0) {
                Result result = new Result();
                result.setCode(1);
                result.setMsg("请将打分不为0的数据全部上传附件之后再提交CM审批.");
                return result;
            }
        }
        return null;
    }

    private String getManufactureCodesCntSql(RatingTaskBean task, Long userId) {
        String mCodeInSql = null;
        Integer batchId = Integer.valueOf(task.getY()+task.getM());
        if(CommonConst.Dimension.T.getCode().equals(task.getD())) {
            String batchIn = IndicatorRuleGenerator.getBatchLast(batchId, 6);
            mCodeInSql = "SELECT count(DISTINCT pbs.MANUFACTURERCODE, pbs.CODES) FROM PERF_CATEGORYS_RATER pcr " +
                    " JOIN MANUFACTURER_SUPPLIER_REL msr ON pcr.CODES = msr.CATEGORYSCODE " +
                    " JOIN PERF_BI_SOURCEDATA pbs ON pbs.CODES = msr.CATEGORYSCODE AND (pbs.MANUFACTURERCODE = msr.MANUFACTURECODE OR pbs.MANUFACTURERCODE = msr.SUPPLIERCODE)" +
                    " WHERE pbs.BATCHID IN ("+batchIn+") AND pcr."+task.getD()+"RATERUSERID = " + userId;
        } else if(CommonConst.Dimension.C.getCode().equals(task.getD())) {
            String batchIn = IndicatorRuleGenerator.getBatchLast(batchId, 3);
            mCodeInSql = "SELECT count(DISTINCT pbs.MANUFACTURERCODE, pbs.CODES) FROM PERF_CATEGORYS_RATER pcr " +
                    " JOIN MANUFACTURER_SUPPLIER_REL msr ON pcr.CODES = msr.CATEGORYSCODE " +
                    " JOIN PERF_BI_SOURCEDATA pbs ON pbs.CODES = msr.CATEGORYSCODE AND (pbs.MANUFACTURERCODE = msr.MANUFACTURECODE OR pbs.MANUFACTURERCODE = msr.SUPPLIERCODE)" +
                    " WHERE pbs.BATCHID IN ("+batchIn+") AND pcr."+task.getD()+"RATERUSERID = " + userId + " AND pbs.INDICATORCODE = '" + Constants.INDICATOR_CODE_BI_COST_REDUCTION_RATE +"'";
        } else if(CommonConst.Dimension.D.getCode().equals(task.getD())) {
            mCodeInSql = "SELECT count(DISTINCT pbs.MANUFACTURERCODE, pbs.CODES) FROM PERF_CATEGORYS_RATER pcr " +
                    " JOIN MANUFACTURER_SUPPLIER_REL msr ON pcr.CODES = msr.CATEGORYSCODE " +
                    " JOIN PERF_BI_SOURCEDATA pbs ON pbs.CODES = msr.CATEGORYSCODE AND (pbs.MANUFACTURERCODE = msr.MANUFACTURECODE OR pbs.MANUFACTURERCODE = msr.SUPPLIERCODE)" +
                    " WHERE pbs.BATCHID = "+batchId+" AND pcr."+task.getD()+"RATERUSERID = " + userId + " AND pbs.INDICATORCODE = '" + Constants.INDICATOR_CODE_BI_ACCEPTANCE_RATE_OF_INCOMING_MATERIAL +"'";
        } else {//Q
            mCodeInSql = "SELECT count(DISTINCT pbs.MANUFACTURERCODE, pbs.CODES) FROM PERF_CATEGORYS_RATER pcr " +
                    " JOIN MANUFACTURER_SUPPLIER_REL msr ON pcr.CODES = msr.CATEGORYSCODE " +
                    " JOIN PERF_BI_SOURCEDATA pbs ON pbs.CODES = msr.CATEGORYSCODE AND (pbs.MANUFACTURERCODE = msr.MANUFACTURECODE OR pbs.MANUFACTURERCODE = msr.SUPPLIERCODE)" +
                    " WHERE pbs.BATCHID = "+batchId+" AND pcr."+task.getD()+"RATERUSERID = " + userId + " AND pbs.INDICATORCODE = '" + Constants.INDICATOR_CODE_BI_ACCEPTANCE_RATE_OF_INCOMING_MATERIAL +"'";
        }
        return mCodeInSql;
    }

    @Override
    public void receiveAuditResult(PerformanceApprove performanceApprove) {
        User user = userService.getByAttributes("USERNAME = ?", performanceApprove.getUserName());
        List<RatingTaskBean> taskList = JSONObject.parseArray(performanceApprove.getParamJson(), RatingTaskBean.class);
        updateApproveStatus(taskList, user.getId(), performanceApprove.getStatus());
    }

    private void updateApproveStatus(List<RatingTaskBean> taskList, Long userId, String approveStatus) {
        for(RatingTaskBean task : taskList) {
            //更新任务表
            //审核通过，状态改成已保存，页面不能评分，只能查看
            String taskStatus = String.valueOf(PerformanceIndicatorTaskConstant.getReady());
            String taskStatusMsg = PerformanceIndicatorTaskConstant.getReadyMsg();
            Constants.Performance.RatingStatus ratingStatus = Constants.Performance.RatingStatus.START;
            if(CommonConst.ApproveStatus.APPROVING.getCode().equals(approveStatus)) {
                taskStatus = String.valueOf(PerformanceIndicatorTaskConstant.getApprove());
                taskStatusMsg = PerformanceIndicatorTaskConstant.getApproveMsg();
                ratingStatus = Constants.Performance.RatingStatus.RATING;
            }
            if(CommonConst.ApproveStatus.APPROVED.getCode().equals(approveStatus)) {
                taskStatus = String.valueOf(PerformanceIndicatorTaskConstant.getApproval());
                taskStatusMsg = PerformanceIndicatorTaskConstant.getApprovalMsg();
                ratingStatus = Constants.Performance.RatingStatus.DONE;
            }
            if(CommonConst.ApproveStatus.REJECT.getCode().equals(approveStatus)) {
                taskStatus = String.valueOf(PerformanceIndicatorTaskConstant.getRebut());
                taskStatusMsg = PerformanceIndicatorTaskConstant.getRebutMsg();
                ratingStatus = Constants.Performance.RatingStatus.RATING;
            }
            String taskUpdateSql = "UPDATE PERF_INDICATOR_THRESHOLD_PEOPLE_TASK SET STATUS = ?, STATUSMSG = ? WHERE USERID = ? AND \"YEAR\" = ? AND \"MONTH\" = ? AND DIMENSION = ?";
            jdbcTemplate.update(taskUpdateSql, taskStatus, taskStatusMsg, userId, task.getY(),
                    Integer.valueOf(task.getM()), task.getD());

            //更新定性评分表
            List<PerformanceCategorySRater> pcsrList = searchPcsrList(userId, task.getD());
            String updateSql = "UPDATE PERF_RATING_STATUS_"+task.getD()+" SET STATUS = ?, APPROVESTATUS = ? WHERE BATCH = ? AND CODES = ?";
            String batch = task.getD()+task.getY()+task.getM();
            for(PerformanceCategorySRater pcsr : pcsrList) {
                jdbcTemplate.update(updateSql, ratingStatus.toString(), approveStatus, batch, pcsr.getCodes());
            }
        }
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
        List<PerformanceCategorySRater> pcsrList = jdbcTemplate.query(sql.toString(), new BeanPropertyRowMapper<PerformanceCategorySRater>(PerformanceCategorySRater.class));
        return pcsrList;
    }

    /**
     * 根据用户i查询用户负责的小品类
     * @param userId
     * @return
     */
    private List<PerformanceCategorySRater> searchPcsrList(Long userId, String model) {
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT * FROM PERF_CATEGORYS_RATER WHERE ")
                .append(model).append("RATERUSERID = ").append(userId);
        List<PerformanceCategorySRater> pcsrList = jdbcTemplate.query(sql.toString(), new BeanPropertyRowMapper<PerformanceCategorySRater>(PerformanceCategorySRater.class));
        return pcsrList;
    }

    private PerformanceApprove getPerformanceApprove(String aribaFlowNo, String portalFlowNo, List<RatingTaskBean> taskList) {
        PerformanceApprove performanceApprove = new PerformanceApprove();
        performanceApprove.setUserName(SecurityUtils.getCurrentUser().getUsername());
        performanceApprove.setType(CommonConst.CMApproveType.RATING.getCode());
        performanceApprove.setAribaFlowNo(aribaFlowNo);
        performanceApprove.setPortalFlowNo(portalFlowNo);
        performanceApprove.setStatus(CommonConst.ApproveStatus.APPROVING.getCode());
        performanceApprove.setParamJson(JSON.toJSONString(taskList));
        return performanceApprove;
    }

    /**
     * 构造portal审核的请求内容
     * @return
     */
    private SubmitFlowReq getSubmitFlowReq(List<RatingTaskBean> taskList) {
        User user = SecurityUtils.getCurrentUser();
        user = userService.getByUsername(user.getUsername());
        SubmitFlowReq req = new SubmitFlowReq();
        req.setAriabaFlowNo(UUID.randomUUID().toString());
        req.setFGYSProcAppUserName(user.getName());
        req.setFGYSProcAppUserNo(user.getUsername());
        req.setFCreateUserName(user.getName());
        req.setFCreateUserNo(user.getUsername());
        req.setFProcInsName("【"+user.getName()+"】发起的供应商绩效定性评分审批流程");
        req.setFType(CommonConst.CMApproveType.RATING.getMsg());
        RatingTaskBean ratingTaskBean = taskList.get(0);
        req.setFMapLink(String.format(urlRatingView, ratingTaskBean.getId(), ratingTaskBean.getD(), ratingTaskBean.getY(), ratingTaskBean.getM(), user.getUsername()));
        req.setFIsDGrade(getFIsDGrade(user.getId(),taskList));
        req.setFProcessSpecificContent("【"+user.getName()+"】申请修改供应商绩效定性评分");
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

    /**
     * 只要有任何一个维度评级为D级，则需发送CD审批
     * @param userId
     * @param taskList
     * @return 需要CD审批，返回是；不需要CD审批返回false
     */
    private String getFIsDGrade(Long userId, List<RatingTaskBean> taskList) {
        //获取所有【加减分项】的指标，Map<指标Id，指标>
        Map<Long, PerformanceIndicator> scoreItemIndicatorMap = performanceProcess.getAllScoreItemIndicator();
        for(RatingTaskBean task : taskList) {
            String batch = task.getD()+task.getY()+task.getM();
            List<PerformanceCategorySRater> pcsrList = searchPcsrList(userId, task.getD());
            for(PerformanceCategorySRater sRater : pcsrList) {
                //获取定性评分
                String sql = "SELECT MANUFACTURERID, MANUFACTURERTYPE, INDICATORID, SCORE FROM PERF_RATING_STATUS_"+task.getD()+" WHERE BATCH = ? AND CODES = ?";
                List<PerformanceRatingStatusC> ratingList = jdbcTemplate.query(sql,
                        new BeanPropertyRowMapper<PerformanceRatingStatusC>(PerformanceRatingStatusC.class), batch, sRater.getCodes());
                if(CollectionUtils.isEmpty(ratingList)) {
                    continue;
                }
                Map<String, Map<Long, BigDecimal>> scoreMap = new HashMap<>();
                for(PerformanceRatingStatusC rating : ratingList) {
                    String key = rating.getManufacturerType()+rating.getManufacturerId();
                    if(scoreMap.containsKey(key)) {
                        scoreMap.get(key).put(rating.getIndicatorId(), new BigDecimal(rating.getScore()));
                    } else {
                        Map<Long, BigDecimal> info = new HashMap<>();
                        info.put(rating.getIndicatorId(), new BigDecimal(rating.getScore()));
                        scoreMap.put(key, info);
                    }
                }
                for(Map.Entry<String, Map<Long, BigDecimal>> entry : scoreMap.entrySet()) {
                    String level = performanceProcess.calcLevel(entry.getValue(), sRater.getCodes(), scoreItemIndicatorMap);
                    if("D".equals(level))
                        return "是";
                }
                //
            }
        }
        return "否";
    }

    @Override
    //@Transactional(propagation = Propagation.REQUIRED, isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public void performanceRatingDetail(Date date) throws Exception {
        List<PerformanceIndicator> indicatorList = performanceIndicatorService.getAllByAttributes("ISDEL=? AND TYPE=?", "N", "Qualitative");
        Map<String, List<PerformanceIndicator>> indicatorMap = indicatorList.stream().collect(Collectors.groupingBy(PerformanceIndicator::getDimension));
        //查找制造商数据
        String sql = "SELECT DISTINCT m.ID manufactureId , r.MANUFACTURECODE , r.CATEGORYSCODE FROM MANUFACTURER_SUPPLIER_REL r JOIN MANUFACTURER m ON r.MANUFACTURECODE = m.CODE";
        List<ManufacturerSupplierRel> list = jdbcTemplate.query(sql, new BeanPropertyRowMapper<ManufacturerSupplierRel>(ManufacturerSupplierRel.class));
        doPerformanceRatingDetail(list, CommonConst.SupplierType.AML.getCode(), indicatorMap, date);
        //插入供应商数据
        sql = "SELECT DISTINCT m.ID manufactureId , r.SUPPLIERCODE MANUFACTURECODE , r.CATEGORYSCODE FROM MANUFACTURER_SUPPLIER_REL r JOIN SUPPLIER m ON r.SUPPLIERCODE = m.CODE";
        list = jdbcTemplate.query(sql, new BeanPropertyRowMapper<ManufacturerSupplierRel>(ManufacturerSupplierRel.class));
        doPerformanceRatingDetail(list, CommonConst.SupplierType.AVL.getCode(), indicatorMap, date);
    }

    /**
     */
    private void doPerformanceRatingDetail(List<ManufacturerSupplierRel> relList, String type, Map<String, List<PerformanceIndicator>> indicatorMap, Date date) {
        List<PerformanceIndicator> indicatorListT = indicatorMap.get(CommonConst.Dimension.T.getCode());
        List<PerformanceIndicator> indicatorListQ = indicatorMap.get(CommonConst.Dimension.Q.getCode());
        List<PerformanceIndicator> indicatorListD = indicatorMap.get(CommonConst.Dimension.D.getCode());
        List<PerformanceIndicator> indicatorListC = indicatorMap.get(CommonConst.Dimension.C.getCode());
        String batchT = IndicatorRuleGenerator.batchGenerateByCurrent(new PerformanceRatingStatusT(), date);
        String batchQ = IndicatorRuleGenerator.batchGenerateByCurrent(new PerformanceRatingStatusQ(), date);
        String batchD = IndicatorRuleGenerator.batchGenerateByCurrent(new PerformanceRatingStatusD(), date);
        String batchC = IndicatorRuleGenerator.batchGenerateByCurrent(new PerformanceRatingStatusC(), date);
        int cntT = performanceRatingStatusTService.getCount("BATCH=? AND MANUFACTURERTYPE=?", batchT, type);
        int cntQ = performanceRatingStatusQService.getCount("BATCH=? AND MANUFACTURERTYPE=?", batchQ, type);
        int cntD = performanceRatingStatusDService.getCount("BATCH=? AND MANUFACTURERTYPE=?", batchD, type);
        int cntC = performanceRatingStatusCService.getCount("BATCH=? AND MANUFACTURERTYPE=?", batchC, type);

        for(ManufacturerSupplierRel rel : relList) {
            //大于0，生成过则跳过
            if(cntT == 0) {
                String batchIn = IndicatorRuleGenerator.getBatchLast(Integer.valueOf(batchT.substring(1)), 6);
                String sql = "SELECT count(1) FROM MANUFACTURER_SUPPLIER_REL msr JOIN PERF_BI_SOURCEDATA pbs ON pbs.CODES = msr.CATEGORYSCODE AND (pbs.MANUFACTURERCODE = msr.MANUFACTURECODE OR pbs.MANUFACTURERCODE = msr.SUPPLIERCODE)" +
                        " WHERE pbs.BATCHID IN ("+batchIn+") AND pbs.MANUFACTURERCODE = ? AND msr.CATEGORYSCODE = ?";
                Integer numT = performanceIndicatorService.getJDBCTemplate().queryForObject(sql, Integer.class, rel.getManufactureCode(), rel.getCategorySCode());
                if(numT > 0) {
                    List<PerformanceRatingStatusT> list = new ArrayList<>();
                    for (PerformanceIndicator indicator : indicatorListT) {
                        PerformanceRatingStatusT status = new PerformanceRatingStatusT();
                        status.setBatch(batchT);
                        status.setManufacturerId(rel.getManufactureId());
                        status.setManufacturerCode(rel.getManufactureCode());
                        status.setManufacturerType(type);
                        status.setIndicatorId(indicator.getId());
                        status.setIndicatorCode(indicator.getIndicatorCode());
                        status.setCodes(rel.getCategorySCode());
                        status.setStatus(Constants.Performance.RatingStatus.START.toString());
                        status.setScore(0);//默认0分
                        status.setApproveStatus(CommonConst.ApproveStatus.SUBMIT.getCode());
                        status.setCreatedBy("system");
                        status.setCreatedOn(new Date());
                        status.setModifiedBy(status.getCreatedBy());
                        status.setModifiedOn(status.getCreatedOn());
                        list.add(status);
                    }
                    performanceRatingStatusTService.batchUpdate(list);
                }
            }
            boolean isAddQ = false;
            if(cntQ == 0) {
                String sql = "SELECT count(1) FROM MANUFACTURER_SUPPLIER_REL msr JOIN PERF_BI_SOURCEDATA pbs ON pbs.CODES = msr.CATEGORYSCODE AND (pbs.MANUFACTURERCODE = msr.MANUFACTURECODE OR pbs.MANUFACTURERCODE = msr.SUPPLIERCODE)" +
                        " WHERE pbs.BATCHID = ? AND pbs.MANUFACTURERCODE = ? AND pbs.INDICATORCODE = ? AND msr.CATEGORYSCODE = ?";
                Integer numQD = performanceIndicatorService.getJDBCTemplate().queryForObject(sql, Integer.class, Integer.valueOf(batchQ.substring(1)), rel.getManufactureCode(), Constants.INDICATOR_CODE_BI_ACCEPTANCE_RATE_OF_INCOMING_MATERIAL, rel.getCategorySCode());
                if(numQD > 0) {
                    isAddQ = true;
                    List<PerformanceRatingStatusQ> list = new ArrayList<>();
                    for (PerformanceIndicator indicator : indicatorListQ) {
                        PerformanceRatingStatusQ status = new PerformanceRatingStatusQ();
                        status.setBatch(batchQ);
                        status.setManufacturerId(rel.getManufactureId());
                        status.setManufacturerCode(rel.getManufactureCode());
                        status.setManufacturerType(type);
                        status.setIndicatorId(indicator.getId());
                        status.setIndicatorCode(indicator.getIndicatorCode());
                        status.setCodes(rel.getCategorySCode());
                        status.setStatus(Constants.Performance.RatingStatus.START.toString());
                        status.setScore(0);//默认0分
                        status.setApproveStatus(CommonConst.ApproveStatus.SUBMIT.getCode());
                        status.setCreatedBy("system");
                        status.setCreatedOn(new Date());
                        status.setModifiedBy(status.getCreatedBy());
                        status.setModifiedOn(status.getCreatedOn());
                        list.add(status);
                    }
                    performanceRatingStatusQService.batchUpdate(list);
                }
            }
            if(cntD == 0) {
                if(isAddQ) {
                    List<PerformanceRatingStatusD> list = new ArrayList<>();
                    for (PerformanceIndicator indicator : indicatorListD) {
                        PerformanceRatingStatusD status = new PerformanceRatingStatusD();
                        status.setBatch(batchD);
                        status.setManufacturerId(rel.getManufactureId());
                        status.setManufacturerCode(rel.getManufactureCode());
                        status.setManufacturerType(type);
                        status.setIndicatorId(indicator.getId());
                        status.setIndicatorCode(indicator.getIndicatorCode());
                        status.setCodes(rel.getCategorySCode());
                        status.setStatus(Constants.Performance.RatingStatus.START.toString());
                        status.setScore(0);//默认0分
                        status.setApproveStatus(CommonConst.ApproveStatus.SUBMIT.getCode());
                        status.setCreatedBy("system");
                        status.setCreatedOn(new Date());
                        status.setModifiedBy(status.getCreatedBy());
                        status.setModifiedOn(status.getCreatedOn());
                        list.add(status);
                    }
                    performanceRatingStatusDService.batchUpdate(list);
                }
            }
            if(cntC == 0) {
                String batchIn = IndicatorRuleGenerator.getBatchLast(Integer.valueOf(batchC.substring(1)), 3);
                String sql = "SELECT count(1) FROM MANUFACTURER_SUPPLIER_REL msr JOIN PERF_BI_SOURCEDATA pbs ON pbs.CODES = msr.CATEGORYSCODE AND (pbs.MANUFACTURERCODE = msr.MANUFACTURECODE OR pbs.MANUFACTURERCODE = msr.SUPPLIERCODE)" +
                        " WHERE pbs.BATCHID IN ("+batchIn+") AND pbs.MANUFACTURERCODE = ? AND pbs.INDICATORCODE = ? AND msr.CATEGORYSCODE = ?";
                Integer numC = performanceIndicatorService.getJDBCTemplate().queryForObject(sql, Integer.class, rel.getManufactureCode(), Constants.INDICATOR_CODE_BI_COST_REDUCTION_RATE, rel.getCategorySCode());
                if(numC > 0) {
                    List<PerformanceRatingStatusC> list = new ArrayList<>();
                    for (PerformanceIndicator indicator : indicatorListC) {
                        PerformanceRatingStatusC status = new PerformanceRatingStatusC();
                        status.setBatch(batchC);
                        status.setManufacturerId(rel.getManufactureId());
                        status.setManufacturerCode(rel.getManufactureCode());
                        status.setManufacturerType(type);
                        status.setIndicatorId(indicator.getId());
                        status.setIndicatorCode(indicator.getIndicatorCode());
                        status.setCodes(rel.getCategorySCode());
                        status.setStatus(Constants.Performance.RatingStatus.START.toString());
                        status.setScore(0);//默认0分
                        status.setApproveStatus(CommonConst.ApproveStatus.SUBMIT.getCode());
                        status.setCreatedBy("system");
                        status.setCreatedOn(new Date());
                        status.setModifiedBy(status.getCreatedBy());
                        status.setModifiedOn(status.getCreatedOn());
                        list.add(status);
                    }
                    performanceRatingStatusCService.batchUpdate(list);
                }
            }
        }
    }

}
