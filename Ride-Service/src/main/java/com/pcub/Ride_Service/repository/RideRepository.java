package com.pcub.Ride_Service.repository;

import com.pcub.Ride_Service.entity.Ride;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface RideRepository extends JpaRepository<Ride, Long> {

    @Modifying
    @Transactional
    @Query("UPDATE Ride r SET r.status = 'ASSIGNED', r.driverId = :driverId WHERE r.rideId = :rideId AND r.status = 'REQUESTED'")
    int assignRide(@Param("rideId") Long rideId, @Param("driverId") Long driverId);

}

