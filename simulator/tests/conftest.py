def pytest_collection_modifyitems(session, config, items):
    for item in items:
        for marker in item.iter_markers(name="requirements"):
            item.user_properties.append(("requirements", ",".join(marker.args)))
