package tv.medusa.app.data.remote.tmdb

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import tv.medusa.app.data.remote.ApiConfig

interface TmdbApiService {

    @GET("trending/all/week")
    suspend fun getTrending(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbTrendingResponse

    @GET("trending/all/day")
    suspend fun getTrendingDay(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbTrendingResponse

    @GET("trending/movie/day")
    suspend fun getTrendingMoviesDay(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
        @Query("language") language: String = "es-ES"
    ): TmdbTrendingResponse

    @GET("trending/tv/day")
    suspend fun getTrendingTvDay(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
        @Query("language") language: String = "es-ES"
    ): TmdbTrendingResponse

    @GET("movie/{movie_id}/recommendations")
    suspend fun getMovieRecommendations(
        @Path("movie_id") movieId: Long,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbTrendingResponse

    @GET("movie/{movie_id}")
    suspend fun getMovieDetails(
        @Path("movie_id") movieId: Long,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbMovieDetailDto

    @GET("tv/{series_id}/recommendations")
    suspend fun getTvRecommendations(
        @Path("series_id") seriesId: Long,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbTrendingResponse

    @GET("tv/{series_id}")
    suspend fun getTvDetails(
        @Path("series_id") seriesId: Long,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbTvDetailDto

    @GET("movie/{movie_id}/videos")
    suspend fun getMovieVideos(
        @Path("movie_id") movieId: Long,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbVideosResponse

    @GET("tv/{series_id}/videos")
    suspend fun getTvVideos(
        @Path("series_id") seriesId: Long,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbVideosResponse

    @GET("discover/movie")
    suspend fun discoverMoviesByGenre(
        @Query("api_key") apiKey: String,
        @Query("with_genres") genreId: String,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbTrendingResponse

    @GET("discover/tv")
    suspend fun discoverTvByGenre(
        @Query("api_key") apiKey: String,
        @Query("with_genres") genreId: String,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbTrendingResponse

    @GET("discover/movie")
    suspend fun discoverMoviesByProvider(
        @Query("api_key") apiKey: String,
        @Query("with_watch_providers", encoded = true) providerId: String,
        @Query("watch_region") watchRegion: String = ApiConfig.TMDB_WATCH_REGION,
        @Query("with_watch_monetization_types") monetizationTypes: String? = "flatrate|free|ads",
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("vote_count.gte") voteCountGte: Int? = null,
        @Query("page") page: Int = 1,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbTrendingResponse

    @GET("discover/tv")
    suspend fun discoverTvByProvider(
        @Query("api_key") apiKey: String,
        @Query("with_watch_providers", encoded = true) providerId: String,
        @Query("watch_region") watchRegion: String = ApiConfig.TMDB_WATCH_REGION,
        @Query("with_watch_monetization_types") monetizationTypes: String? = "flatrate|free|ads",
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("vote_count.gte") voteCountGte: Int? = null,
        @Query("page") page: Int = 1,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbTrendingResponse

    @GET("discover/movie")
    suspend fun discoverPopularMovies(
        @Query("api_key") apiKey: String,
        @Query("watch_region") watchRegion: String = ApiConfig.TMDB_WATCH_REGION,
        @Query("with_watch_monetization_types") monetizationTypes: String = "flatrate|free|ads",
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("page") page: Int = 1,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbTrendingResponse

    @GET("discover/tv")
    suspend fun discoverPopularTv(
        @Query("api_key") apiKey: String,
        @Query("watch_region") watchRegion: String = ApiConfig.TMDB_WATCH_REGION,
        @Query("with_watch_monetization_types") monetizationTypes: String = "flatrate|free|ads",
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("page") page: Int = 1,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbTrendingResponse

    @GET("movie/top_rated")
    suspend fun getTopRatedMovies(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbTrendingResponse

    @GET("tv/top_rated")
    suspend fun getTopRatedTv(
        @Query("api_key") apiKey: String,
        @Query("page") page: Int = 1,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbTrendingResponse

    @GET("discover/movie")
    suspend fun discoverSeasonalMovies(
        @Query("api_key") apiKey: String,
        @Query("with_keywords") withKeywords: String? = null,
        @Query("with_genres") withGenres: String? = null,
        @Query("without_genres") withoutGenres: String? = null,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("page") page: Int = 1,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbTrendingResponse

    @GET("movie/{movie_id}/credits")
    suspend fun getMovieCredits(
        @Path("movie_id") movieId: Long,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbCreditsResponse

    @GET("tv/{series_id}/credits")
    suspend fun getTvCredits(
        @Path("series_id") seriesId: Long,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbCreditsResponse

    @GET("search/person")
    suspend fun searchPeople(
        @Query("api_key") apiKey: String,
        @Query("query") query: String,
        @Query("page") page: Int = 1,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbPersonSearchResponse

    @GET("person/{person_id}")
    suspend fun getPersonDetails(
        @Path("person_id") personId: Long,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbPersonDetailDto

    @GET("person/{person_id}/combined_credits")
    suspend fun getPersonCombinedCredits(
        @Path("person_id") personId: Long,
        @Query("api_key") apiKey: String,
        @Query("language") language: String = ApiConfig.TMDB_LANGUAGE
    ): TmdbPersonCombinedCreditsResponse
}
