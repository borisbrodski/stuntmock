package org.openbrod.stuntmock.unit;

import static org.openbrod.stuntmock.Stunt.*;
import static org.junit.jupiter.api.Assertions.*;

import javax.stuntfakes.LibraryGateway;
import javax.stuntfakes.LibraryService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.StuntExtension;
import org.openbrod.stuntmock.StuntSettings;
import org.openbrod.stuntmock.TypeResolver;

/**
 * A class in a {@code javax} package is a JDK class only if the JDK's class loaders define it. Libraries such as
 * JPA, CDI or the servlet API live in {@code javax} packages on the class path; Stunt treats them like any other
 * class: the whole hierarchy is instrumented and type resolvers are asked.
 */
@ExtendWith(StuntExtension.class)
class LibraryPackageTest {

    @Test
    void inheritedMethodsOfALibraryClassAreIntercepted() {
        stub(LibraryService.class);
        LibraryService service = new LibraryService();
        assertNull(service.own());
        assertNull(service.inherited(), "the superclass in the javax package is part of the hierarchy");
    }

    @Test
    void resolversAreAskedForLibraryInterfaces() {
        LibraryGateway located = new LibraryGateway.Impl();
        TypeResolver resolver = type -> type == LibraryGateway.class ? located : null;
        StuntSettings.addTypeResolver(resolver);
        try {
            LibraryGateway handle = stub(LibraryGateway.class);
            assertSame(located, handle);
            when(() -> handle.call()).thenReturn("stubbed");
            assertEquals("stubbed", new LibraryGateway.Impl().call());
        }
        finally {
            StuntSettings.removeTypeResolver(resolver);
        }
    }
}
