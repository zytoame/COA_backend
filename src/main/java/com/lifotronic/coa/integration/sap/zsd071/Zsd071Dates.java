package com.lifotronic.coa.integration.sap.zsd071;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class Zsd071Dates {
    private LocalDate productionDate;
    private LocalDate expiryDate;
}
