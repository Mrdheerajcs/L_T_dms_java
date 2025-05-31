package com.dmsBackend.service;




import com.dmsBackend.response.ArchiveRequestDTO;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.io.ByteArrayResource;
import java.io.IOException;
import java.util.List;

public interface ArchiveService {

    void streamArchive(ArchiveRequestDTO filterDTO, HttpServletResponse response) throws IOException;

    String createAndStoreArchive(ArchiveRequestDTO filterDTO) throws IOException;
}
