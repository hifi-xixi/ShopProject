package com.ecommerce.controller;

import com.ecommerce.exception.BusinessException;
import com.ecommerce.service.ICouponService;
import com.ecommerce.util.R;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class CouponControllerTest {

    private final ICouponService couponService = mock(ICouponService.class);

    @Test
    void rejectsWrongInternalToken() {
        CouponController controller = new CouponController(couponService, "secret-token");

        assertThrows(BusinessException.class, () -> controller.grantNewUser("wrong", 1L));
        verifyNoInteractions(couponService);
    }

    @Test
    void rejectsMissingInternalToken() {
        CouponController controller = new CouponController(couponService, "secret-token");

        assertThrows(BusinessException.class, () -> controller.grantNewUser(null, 1L));
        verifyNoInteractions(couponService);
    }

    @Test
    void rejectsEmptyHeaderWhenInternalTokenIsNotConfigured() {
        CouponController controller = new CouponController(couponService, "");

        assertThrows(BusinessException.class, () -> controller.grantNewUser("", 1L));
        verifyNoInteractions(couponService);
    }

    @Test
    void grantsNewUserCouponWhenTokenMatches() {
        CouponController controller = new CouponController(couponService, "secret-token");

        R<Void> result = controller.grantNewUser("secret-token", 1L);

        assertEquals(200, result.getCode());
        verify(couponService).grantNewUserCoupon(1L);
    }
}
