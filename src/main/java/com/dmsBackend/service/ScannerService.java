package com.dmsBackend.service;

import com.dmsBackend.exception.ScannerException;

import java.io.File;
import java.io.IOException;

public interface ScannerService {

    File scanDocument() throws ScannerException;
}
