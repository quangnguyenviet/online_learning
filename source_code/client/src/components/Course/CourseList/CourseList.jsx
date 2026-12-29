import CourseCard from "../CourseCard/CourseCard";
import { useNavigate } from "react-router-dom";
import "./style.scss";

export default function CourseList(props) {
    console.log(props)
    const { courses } = props;
    const navigation = useNavigate();

    const handleClick = (courseId) => {
        if (!courseId) return;
        navigation(`/courses/${courseId}`);
    };

    return (
        <div className="course-list">
            {courses.map((course) => (
                <CourseCard
                    course={course}
                    key={course.id}
                    handleClick={handleClick}
                    showPrice={true}
                    showProgress={false}
                />
            ))}
        </div>
    );
}