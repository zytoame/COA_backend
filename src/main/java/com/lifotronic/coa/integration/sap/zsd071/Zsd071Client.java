package com.lifotronic.coa.integration.sap.zsd071;

import com.lifotronic.coa.integration.sap.SapCallResult;

import java.util.List;
import java.util.Map;

public interface Zsd071Client {
    SapCallResult<List<String>> queryMatchedGernr(Map<String, Object> searchParams);

    SapCallResult<Zsd071Dates> queryDatesByGernr(String gernr);

    SapCallResult<String> queryStandardTypeByGernr(String gernr);
}
