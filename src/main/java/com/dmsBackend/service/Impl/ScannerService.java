package com.dmsBackend.service.Impl;

import com.dmsBackend.exception.ScannerException;

import java.io.File;

public interface ScannerService {
    File scanDocument() throws ScannerException;
}
