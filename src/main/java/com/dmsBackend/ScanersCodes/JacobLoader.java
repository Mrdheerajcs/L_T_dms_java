import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public class JacobLoader {

    public static void loadJacob() throws IOException {
        String dllName = System.getProperty("os.arch").contains("64")
                ? "jacob-1.21-x64.dll"
                : "jacob-1.21-x86.dll";

        File dllSource = new File("lib/" + dllName);
        File dllDest = new File(System.getProperty("java.io.tmpdir"), dllName);

        // Copy DLL to temp directory
        Files.copy(dllSource.toPath(), dllDest.toPath(),
                StandardCopyOption.REPLACE_EXISTING);

        // Load the DLL
        System.load(dllDest.getAbsolutePath());
    }
}