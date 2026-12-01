package com.siga.web;
import com.siga.web.service.Modules;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ModulesTest {
 @Test void exactlyTwentyAllowlistedTables(){var m=new Modules();assertEquals(20,m.all().size());assertNull(m.find("sys.tables"));}
 @Test void studentCannotBrowseArbitraryRecords(){assertFalse(new Modules().find("Estudiantes").permits(java.util.Set.of("ESTUDIANTE")));}
 @Test void paymentsReadOnly(){assertFalse(new Modules().find("Pagos").editable());}
}
