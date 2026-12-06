package com.campus.lostfound.repository;

import com.campus.lostfound.model.Match;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MatchRepository extends MongoRepository<Match, String> {

    Optional<Match> findByLostItemIdAndFoundItemId(String lostItemId, String foundItemId);

    List<Match> findByLostItemIdOrderByMatchScoreDesc(String lostItemId);

    List<Match> findByFoundItemIdOrderByMatchScoreDesc(String foundItemId);

    List<Match> findByLostItemIdInOrFoundItemIdInOrderByMatchScoreDesc(
            Collection<String> lostItemIds,
            Collection<String> foundItemIds
    );
}
