package com.dmsBackend.ScanersCodes;

import com.dmsBackend.utils.ScannerExecutor;
import org.springframework.stereotype.Service;

@Service
public class ScannerServiceImpl implements ScanService{

    @Override
    public String scanDocument(ScannerRequest request) throws Exception {

        String[] command = {
                "C:\\Users\\INTEK\\Desktop\\naps2\\NAPS2.Console.exe",
                "scan",
                "--output", request.getOutputPath(),
                "--format", request.getFormat(),
                "--device", request.getDeviceName(),
                "--dpi", String.valueOf(request.getDpi())
        };

        return ScannerExecutor.executeCommand(command);
    }
}
