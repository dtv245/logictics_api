package com.company.logicstic.dto.truck;

import com.company.logicstic.common.PersonNames;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.Truck;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TruckViewTest {

    @Test
    void bug11_viewCarriesTheAdrOrangePlateSoAnEditFormCanSendItBack() {
        Truck truck = new Truck();
        truck.setAdrEquipmentOrangePlateNumber("33/1203");

        assertEquals("33/1203", TruckView.from(truck).adrEquipmentOrangePlateNumber());
    }

    @Test
    void bug11_driverNamesNeverContainTheTextNull() {
        Truck truck = new Truck();
        truck.setMainDriver(employee("An", null));
        truck.setSecondaryDriver(employee(" ", "  Bình "));

        TruckView view = TruckView.from(truck);

        assertEquals("An", view.mainDriverName());
        assertEquals("Bình", view.secondaryDriverName());
    }

    @Test
    void personNamesJoinsOnlyNonBlankParts() {
        assertEquals("Nguyễn An", PersonNames.fullName(" Nguyễn ", "An"));
        assertEquals("An", PersonNames.fullName(null, "An"));
        assertNull(PersonNames.fullName(null, " "));
    }

    private static Employee employee(String firstName, String lastName) {
        Employee employee = new Employee();
        employee.setFirstName(firstName);
        employee.setLastName(lastName);
        return employee;
    }
}
