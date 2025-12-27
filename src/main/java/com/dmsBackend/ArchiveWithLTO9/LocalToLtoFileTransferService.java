//package com.dmsBackend.ArchiveWithLTO9;
//
//import com.dmsBackend.entity.DocumentDetails;
//import com.dmsBackend.entity.DocumentHeader;
//import org.springframework.stereotype.Service;
//
//import java.nio.file.Files;
//import java.nio.file.Path;
//import java.nio.file.Paths;
//import java.nio.file.StandardCopyOption;
//
//@Service
//public class LocalToLtoFileTransferService implements LtoFileTransferService {
//
//    private static final String LTO_ROOT = "/mnt/lto9";
//
//    @Override
//    public String transfer(DocumentDetails doc) throws Exception {
//
//        Path source = Paths.get(doc.getPath());
//
//        if (!Files.exists(source)) {
//            throw new IllegalStateException("Source file missing: " + source);
//        }
//
//        Path target = buildLtoPath(doc);
//
//        Files.createDirectories(target.getParent());
//
//        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
//        Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
//        Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
//
//        return target.toString();
//    }
//
//    private Path buildLtoPath(DocumentDetails doc) {
//
//        DocumentHeader h = doc.getDocumentHeader();
//
//        return Paths.get(
//                LTO_ROOT,
//                "BR_" + h.getEmployee().getBranch().getId(),
//                "DEPT_" + h.getEmployee().getDepartment().getId(),
//                "CAT_" + h.getCategoryMaster().getId(),
//                "YEAR_" + doc.getYearMaster().getName(),
//                "DOC_" + h.getId(),
//                doc.getDocName()
//        );
//    }
//}
