package org.openbrod.stuntmock.unit;

import static org.openbrod.stuntmock.Stunt.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.Stub;
import org.openbrod.stuntmock.StuntExtension;
import org.openbrod.stuntmock.fakes.PriceService;

/**
 * Instance mocks ({@code stubProxy}, {@code @Stub(proxy = true)}) of types that are not public: the proxy class
 * is defined in the package and class loader of the type it stands for, so visibility never matters. One proxy
 * class exists per type for the whole JVM; every declaration gets its own instance.
 */
@ExtendWith(StuntExtension.class)
class InstanceMockTest {

    interface PackagePrivateService {
        String name();
    }

    abstract static class PackagePrivateTemplate {

        abstract String part();

        String whole() {
            return "[" + part() + "]";
        }
    }

    private interface PrivateService {
        int count();
    }

    @Test
    void packagePrivateInterface() {
        PackagePrivateService service = stubProxy(PackagePrivateService.class);
        when(() -> service.name()).thenReturn("stubbed");
        assertEquals("stubbed", service.name());
    }

    /** Package-private abstract methods can only be implemented from the same package. */
    @Test
    void packagePrivateAbstractClassWithPackagePrivateMethods() {
        PackagePrivateTemplate template = stubProxy(PackagePrivateTemplate.class);
        when(() -> template.part()).thenReturn("x");
        assertEquals("x", template.part());
        assertNull(template.whole());                 // an instance mock has no original code
    }

    @Test
    void privateNestedInterface(@Stub(proxy = true) PrivateService service) {
        when(() -> service.count()).thenReturn(7);
        assertEquals(7, service.count());
    }

    @Test
    void theProxyClassIsDefinedNextToItsType() {
        PackagePrivateService service = stubProxy(PackagePrivateService.class);
        assertEquals(PackagePrivateService.class.getName() + "$StuntProxy", service.getClass().getName());
        assertSame(PackagePrivateService.class.getClassLoader(), service.getClass().getClassLoader());
        assertTrue(service.toString().startsWith("handle of PackagePrivateService@"), service.toString());
    }

    /** One class per type and JVM, however often a test declares the type; this test and the next share it. */
    @Test
    void oneProxyClassPerTypeFirstUse() {
        PriceService prices = stubProxy(PriceService.class);
        REMEMBERED[0] = REMEMBERED[0] == null ? prices.getClass() : REMEMBERED[0];
        assertSame(REMEMBERED[0], prices.getClass());
    }

    @Test
    void oneProxyClassPerTypeSecondUse() {
        PriceService prices = stubProxy(PriceService.class);
        REMEMBERED[0] = REMEMBERED[0] == null ? prices.getClass() : REMEMBERED[0];
        assertSame(REMEMBERED[0], prices.getClass());
        when(() -> prices.rateFor("DE")).thenReturn(0.19);
        assertEquals(0.19, prices.rateFor("DE"));
    }

    private static final Class< ? >[] REMEMBERED = new Class< ? >[1];
}
