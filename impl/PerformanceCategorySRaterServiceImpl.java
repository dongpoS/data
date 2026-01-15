package sap.coe.networkspendmgt.services.impl;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.util.CollectionUtils;
import sap.coe.networkspendmgt.next.security.SecurityUtils;
import sap.coe.networkspendmgt.services.PerformanceCategorySRaterService;
import sap.coe.networkspendmgt.services.UserService;
import sap.coe.networkspendmgt.services.model.PerformanceCategorySRater;
import sap.coe.networkspendmgt.services.model.User;

import java.util.List;
import java.util.StringJoiner;

@Repository
public class PerformanceCategorySRaterServiceImpl extends BaseServiceImpl<PerformanceCategorySRater> implements PerformanceCategorySRaterService {

    @Autowired
    private UserService userService;

    @Override
    public boolean isViewApproveBtn(String type) {
        User user = SecurityUtils.getCurrentUser();
        Integer cnt = getCount("TRATERUSERID = ? OR QRATERUSERID = ? OR DRATERUSERID = ? OR CRATERUSERID = ?",
                user.getId(), user.getId(), user.getId(), user.getId());
        List<String> list = userService.getDimensionList();
        Integer isMustCnt = 0;
        if(! CollectionUtils.isEmpty(list)) {
            StringJoiner sj = new StringJoiner("','");
            list.forEach(obj->sj.add(obj));
            String col = "ISMUSTTHRESHOLD";
            if("MUSTBOTTOMLINE".equals(type)) {
                col = "ISMUSTBOTTOMLINE";
            }
            String sql = "SELECT count(1) FROM PERF_INDICATOR WHERE DIMENSION IN ('"+sj+"') AND ISDEL = 'N' AND "+col+" = 'Y'";
            isMustCnt = userService.getJDBCTemplate().queryForObject(sql, Integer.class);
        }
        if(cnt > 0 && isMustCnt > 0) {
            return true;
        }
        return false;
    }
}
