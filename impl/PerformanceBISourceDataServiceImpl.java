package sap.coe.networkspendmgt.services.impl;

import org.springframework.stereotype.Service;
import sap.coe.networkspendmgt.services.PerformanceBISourceDataService;
import sap.coe.networkspendmgt.services.model.PerformanceBISourceData;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class PerformanceBISourceDataServiceImpl extends BaseServiceImpl<PerformanceBISourceData> implements PerformanceBISourceDataService {

    private List<PerformanceBISourceData> getPerformanceBiSourceDataBy(int batchId, String indicatorCode,int userId) {
        String sql =
                " SELECT DISTINCT PBS.BATCHID ,PBS.MANUFACTURERID ,MANUFACTURERTYPE ,PBS.CODES ,PBS.INDICATORID  " +
                " FROM PERF_CATEGORYS_RATER pcr " +
                " INNER JOIN PERF_INDICATOR pi  " +
                " ON PI.INDICATOR_CODE = :INDICATOR_CODE  " +
                " INNER JOIN PERF_BI_SOURCEDATA PBS " +
                " ON PBS.CODES  = PCR.CODES AND PBS.BATCHID =:BATCH_ID AND PBS.INDICATORID = PI.ID " +
                " WHERE pi.ISDEL != 'Y' and pcr.CRATERUSERID =:USER_ID OR PCR.DRATERUSERID =:USER_ID OR PCR.QRATERUSERID =:USER_ID OR PCR.TRATERUSERID =:USER_ID ";
        return this.queryData(sql,new HashMap<>(){{
            put("BATCH_ID",batchId);
            put("INDICATOR_CODE",indicatorCode);
            put("USER_ID",userId);
        }});
    }

    @Override
    public List<PerformanceBISourceData> getDistinctPerformanceBiSourceDataBy(int batchId, long indicatorId, String manufactureId, String codeS) {
        return this.getAllByAttributes(new HashMap<>(){{
            put("BATCHID",batchId);
            put("INDICATORID",indicatorId);
            put("MANUFACTURERID",manufactureId);
            put("CODES",codeS);
        }});
    }
}
