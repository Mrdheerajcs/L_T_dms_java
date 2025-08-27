package com.dmsBackend.service.Impl;


import com.dmsBackend.entity.YearMaster;
import com.dmsBackend.exception.ResourceNotFoundException;
import com.dmsBackend.payloads.Helper;
import com.dmsBackend.repository.YearMasterRepository;
import com.dmsBackend.service.YearMasterService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class YearMasterServiceImpl implements YearMasterService {
    @Autowired
    YearMasterRepository yearMasterRepository;

    @Override
    public YearMaster saveYearMaster(YearMaster yearMaster) {
        if (!yearMaster.getName().startsWith("20")) {
            throw new IllegalArgumentException("Year must start with '20'");
        }
        int lastTwoDigits = Integer.parseInt(yearMaster.getName().substring(yearMaster.getName().length() - 2));
        if (lastTwoDigits <= 50) {

        } else {
            throw new IllegalArgumentException("Year must end with a number less than or equal to 50");
        }

        if (yearMasterRepository.existsByName(yearMaster.getName())) {
            throw new IllegalArgumentException("Year name already exists");
        }

        yearMaster.setIsActive(1);
        yearMaster.setCreatedOn(Helper.getCurrentTimeStamp());
        yearMaster.setUpdatedOn(Helper.getCurrentTimeStamp());

        return yearMasterRepository.save(yearMaster);
    }

    @Override
    public YearMaster updateYearMaster(YearMaster yearMaster, Integer id) {
        Optional<YearMaster> yearMasterOptional = yearMasterRepository.findById(id);

        if (yearMasterOptional.isPresent()) {
            YearMaster existing = yearMasterOptional.get();

            if (!yearMaster.getName().startsWith("20")) {
                throw new IllegalArgumentException("Year name must start with '20'");
            }

            if (!existing.getName().equals(yearMaster.getName())
                    && yearMasterRepository.existsByName(yearMaster.getName())) {
                throw new IllegalArgumentException("Year name already exists");
            }

            existing.setName(yearMaster.getName());
            existing.setUpdatedOn(Helper.getCurrentTimeStamp());

            return yearMasterRepository.save(existing);
        } else {
            throw new ResourceNotFoundException("YearMaster not found for", "Id", id);
        }
    }

    @Override
    public List<YearMaster> findAllActiveYearMaster(int isActive) {
        return yearMasterRepository.findByIsActive(isActive);
    }
    @Override
    public void deleteByIdYearMaster(Integer id) {
        this.yearMasterRepository.deleteById(id);
    }

    @Override
    public List<YearMaster> findAllYearMaster() {
        return yearMasterRepository.findAllYearMasterOrdered();
    }


    @Override
    public Optional<YearMaster> findYearMasterById(Integer id) {
        return yearMasterRepository.findById(id);
    }

    @Override
    public YearMaster findByIdyear(Integer id) {
        return yearMasterRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("year not found","Id",id));
    }
    @Override
    public YearMaster updateStatus(Integer id, Integer isActive) {
        YearMaster yearMaster = yearMasterRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Type", "id", id));

        yearMaster.setUpdatedOn(Helper.getCurrentTimeStamp());
        yearMaster.setIsActive(isActive);
        return yearMasterRepository.save(yearMaster);
    }
}
