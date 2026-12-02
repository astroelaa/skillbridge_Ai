"""
Search tools for the agent.
"""

import os
from typing import Any, Literal

from langchain_firecrawl import FirecrawlScrape, FirecrawlSearch
from langchain_core.tools import tool
from tavily import TavilyClient


class TavilySearch:
    """Tavily web search tool."""

    @staticmethod
    @tool
    def search_web(
        query: str,
        max_results: int = 5,
        search_depth: Literal["basic", "advanced"] = "basic",
        topic: Literal["general", "news", "finance"] = "general",
    ) -> dict[str, Any]:
        """
        Search the web using Tavily.

        Args:
            query: The search query.

            max_results: Maximum number of search results to return.

            search_depth:
                - "basic": Faster search.
                - "advanced": More comprehensive search.
                Allowed values: "basic", "advanced".

            topic:
                - "general": General web search.
                - "news": News and recent events.
                - "finance": Financial information.
                Allowed values: "general", "news", "finance".

        Returns:
            Tavily search results.
        """
        client = TavilyClient(api_key=os.getenv("tavily"))

        return client.search(
            query=query,
            max_results=max_results,
            search_depth=search_depth,
            topic=topic,
            include_answer=True,
            include_raw_content=False,
        )

    @classmethod
    def get_tools(cls) -> list[Any]:
        """Return Tavily and Firecrawl tools for the agent to choose from."""
        firecrawl_key = os.getenv("firecrawl")
        return [
            cls.search_web,
            FirecrawlSearch(api_key=firecrawl_key),
            FirecrawlScrape(api_key=firecrawl_key),
        ]
